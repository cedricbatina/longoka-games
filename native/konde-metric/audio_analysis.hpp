#pragma once
#include <algorithm>
#include <cmath>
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

inline SpectralSummary spectral_summary(
    const std::vector<double>& samples,double sample_rate) {
  require_audio(samples);
  if(samples.size()>4096||!std::isfinite(sample_rate)||sample_rate<=0)
    throw std::domain_error("invalid spectral analysis parameters");

  const std::size_t n=samples.size();
  const std::size_t bins=n/2+1;
  double weighted=0;
  double magnitude_sum=0;
  SpectralSummary out;
  const double pi=std::acos(-1.0);

  for(std::size_t k=0;k<bins;++k){
    double re=0,im=0;
    for(std::size_t t=0;t<n;++t){
      const double phase=-2*pi*static_cast<double>(k*t)/static_cast<double>(n);
      re+=samples[t]*std::cos(phase);
      im+=samples[t]*std::sin(phase);
    }
    const double mag=std::hypot(re,im);
    const double hz=static_cast<double>(k)*sample_rate/static_cast<double>(n);
    magnitude_sum+=mag;
    weighted+=hz*mag;
    if(mag>out.dominant_magnitude){
      out.dominant_magnitude=mag;
      out.dominant_hz=hz;
    }
  }
  out.centroid_hz=magnitude_sum>0?weighted/magnitude_sum:0;
  return out;
}

} // namespace kongo_math
