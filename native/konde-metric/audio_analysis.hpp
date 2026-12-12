#pragma once
#include <algorithm>
#include <cmath>
#include <complex>
#include <limits>
#include <cstddef>
#include <stdexcept>
#include <vector>

namespace kongo_math {

struct AudioMetrics {
  double peak = 0;
  double rms = 0;
  double mean_absolute = 0;
  double crest_factor = 0;
  double zero_crossing_rate = 0;
};

inline void require_audio(const std::vector<double>& samples) {
  if(samples.empty()||samples.size()>1000000)
    throw std::domain_error("invalid audio sample count");
  for(double s:samples)
    if(!std::isfinite(s)) throw std::domain_error("non-finite audio sample");
}

inline AudioMetrics analyze_audio(const std::vector<double>& samples) {
  require_audio(samples);
  double sum_sq=0;
  double sum_abs=0;
  double peak=0;
  std::size_t crossings=0;
  for(std::size_t i=0;i<samples.size();++i){
    const double a=std::abs(samples[i]);
    peak=std::max(peak,a);
    sum_abs+=a;
    sum_sq+=samples[i]*samples[i];
    if(i>0){
      const bool prev=samples[i-1]>=0;
      const bool cur=samples[i]>=0;
      if(prev!=cur)++crossings;
    }
  }
  AudioMetrics m;
  m.peak=peak;
  m.rms=std::sqrt(sum_sq/static_cast<double>(samples.size()));
  m.mean_absolute=sum_abs/static_cast<double>(samples.size());
  m.crest_factor=m.rms>0?m.peak/m.rms:0;
  m.zero_crossing_rate=samples.size()>1?
    static_cast<double>(crossings)/static_cast<double>(samples.size()-1):0;
  return m;
}

inline std::vector<double> block_rms(
    const std::vector<double>& samples,std::size_t block_size) {
  require_audio(samples);
  if(block_size==0||block_size>65536)
    throw std::domain_error("invalid audio block size");
  std::vector<double> out;
  out.reserve((samples.size()+block_size-1)/block_size);
  for(std::size_t start=0;start<samples.size();start+=block_size){
    const std::size_t end=std::min(samples.size(),start+block_size);
    double sum=0;
    for(std::size_t i=start;i<end;++i)sum+=samples[i]*samples[i];
    out.push_back(std::sqrt(sum/static_cast<double>(end-start)));
  }
  return out;
}

inline std::vector<double> onset_strength(
    const std::vector<double>& samples,std::size_t block_size) {
  const auto env=block_rms(samples,block_size);
  std::vector<double> out(env.size(),0);
  for(std::size_t i=1;i<env.size();++i)
    out[i]=std::max(0.0,env[i]-env[i-1]);
  return out;
}

struct SpectralSummary {
  double centroid_hz = 0;
  double dominant_hz = 0;
  double dominant_magnitude = 0;
};

// Iterative radix-2 FFT. Bluestein preserves the original DFT bins for
// arbitrary lengths, rather than silently changing the frequency grid.
namespace audio_detail {
using Complex = std::complex<double>;
inline void radix2(std::vector<Complex>& a, bool inverse=false) {
  const std::size_t n=a.size();
  for(std::size_t i=1,j=0;i<n;++i){
    std::size_t bit=n>>1;
    for(;j&bit;bit>>=1)j^=bit;
    j^=bit;
    if(i<j)std::swap(a[i],a[j]);
  }
  const double pi=std::acos(-1.0);
  for(std::size_t len=2;len<=n;len*=2){
    const double angle=(inverse?2:-2)*pi/static_cast<double>(len);
    const Complex root(std::cos(angle),std::sin(angle));
    for(std::size_t i=0;i<n;i+=len){
      Complex w(1,0);
      for(std::size_t j=0;j<len/2;++j){
        const Complex u=a[i+j],v=a[i+j+len/2]*w;
        a[i+j]=u+v;a[i+j+len/2]=u-v;w*=root;
      }
    }
  }
  if(inverse)for(auto& x:a)x/=static_cast<double>(n);
}
}

inline std::vector<std::complex<double>> audio_fft(const std::vector<double>& samples) {
  require_audio(samples);
  const std::size_t n=samples.size();
  // Bound convolution workspace to 2 x 131072 complex doubles (~4 MiB).
  if(n>65536)throw std::domain_error("FFT frame exceeds 65536 samples");
  double scale=0;
  for(double x:samples)scale=std::max(scale,std::abs(x));
  if(scale>std::numeric_limits<double>::max()/static_cast<double>(n))
    throw std::domain_error("FFT amplitude overflow");
  using audio_detail::Complex;
  std::vector<Complex> a;
  if((n&(n-1))==0){
    a.assign(samples.begin(),samples.end());
    audio_detail::radix2(a);
  }else{
    std::size_t m=1;
    while(m<2*n-1)m*=2;
    a.resize(m);
    std::vector<Complex> b(m);
    const double pi=std::acos(-1.0);
    for(std::size_t i=0;i<n;++i){
      // Reduce the phase modulo 2N before conversion to double.
      const auto ii=static_cast<unsigned long long>(i)*i;
      const double phase=pi*static_cast<double>(ii%(2*n))/static_cast<double>(n);
      const Complex chirp(std::cos(phase),std::sin(phase));
      a[i]=samples[i]*std::conj(chirp);
      b[i]=chirp;
      if(i)b[m-i]=chirp;
    }
    audio_detail::radix2(a);
    audio_detail::radix2(b);
    for(std::size_t i=0;i<m;++i)a[i]*=b[i];
    audio_detail::radix2(a,true);
    a.resize(n);
    for(std::size_t i=0;i<n;++i){
      const auto ii=static_cast<unsigned long long>(i)*i;
      const double phase=-pi*static_cast<double>(ii%(2*n))/static_cast<double>(n);
      a[i]*=Complex(std::cos(phase),std::sin(phase));
    }
  }
  for(const auto& x:a)if(!std::isfinite(x.real())||!std::isfinite(x.imag()))
    throw std::domain_error("non-finite FFT output");
  return a;
}

inline SpectralSummary spectral_summary(
    const std::vector<double>& samples,double sample_rate) {
  if(!std::isfinite(sample_rate)||sample_rate<=0)
    throw std::domain_error("invalid spectral analysis parameters");
  const auto spectrum=audio_fft(samples);
  const std::size_t n=spectrum.size(),bins=n/2+1;
  SpectralSummary out;
  for(std::size_t k=0;k<bins;++k){
    const double mag=std::abs(spectrum[k]);
    if(mag>out.dominant_magnitude){
      out.dominant_magnitude=mag;
      out.dominant_hz=(static_cast<double>(k)/n)*sample_rate;
    }
  }
  // Normalize weights before summation to avoid amplitude overflow.
  double weighted=0,total=0;
  if(out.dominant_magnitude>0){
    for(std::size_t k=0;k<bins;++k){
      const double weight=std::abs(spectrum[k])/out.dominant_magnitude;
      weighted+=weight*(static_cast<double>(k)/n);
      total+=weight;
    }
    out.centroid_hz=(weighted/total)*sample_rate;
  }
  return out;
}

} // namespace kongo_math
