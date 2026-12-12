#include "audio_analysis.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
#include <vector>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-8){return std::abs(a-b)<=e;}
static void check(bool ok){if(!ok)throw std::runtime_error("audio analysis invariant failed");}

int main(){
  const std::vector<double> s={-1,1,-1,1};
  const auto m=analyze_audio(s);
  check(near(m.peak,1));
  check(near(m.rms,1));
  check(near(m.mean_absolute,1));
  check(near(m.crest_factor,1));
  check(near(m.zero_crossing_rate,1));

  const std::vector<double> blocks={0,0,1,1};
  const auto env=block_rms(blocks,2);
  check(env.size()==2);
  check(near(env[0],0));
  check(near(env[1],1));
  const auto onset=onset_strength(blocks,2);
  check(onset.size()==2&&near(onset[0],0)&&near(onset[1],1));

  const double sr=1024;
  const std::size_t n=1024;
  std::vector<double> tone(n);
  const double pi=std::acos(-1.0);
  for(std::size_t i=0;i<n;++i)
    tone[i]=std::sin(2*pi*64*static_cast<double>(i)/sr);
  const auto spec=spectral_summary(tone,sr);
  check(near(spec.dominant_hz,64,1e-6));
  check(spec.centroid_hz>60&&spec.centroid_hz<68);
  check(spec.dominant_magnitude>0);

  bool rejected=false;
  try{block_rms(s,0);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{spectral_summary(std::vector<double>(65537,0),sr);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  // Compare every complex bin with the former direct DFT, including
  // odd and prime lengths. The reference is test-only.
  for(std::size_t size: {1u,2u,3u,7u,16u,31u,64u,127u}){
    std::vector<double> input(size);
    for(std::size_t i=0;i<size;++i)input[i]=0.6*std::sin(0.7*i)+0.3*std::cos(1.3*i);
    const auto fft=audio_fft(input);
    check(fft.size()==size);
    for(std::size_t k=0;k<size;++k){
      std::complex<double> ref(0,0);
      for(std::size_t i=0;i<size;++i){
        const double phase=-2*pi*static_cast<double>(k*i)/size;
        ref+=input[i]*std::complex<double>(std::cos(phase),std::sin(phase));
      }
      check(std::abs(fft[k]-ref)<1e-8*size);
    }
  }
  const auto silence=spectral_summary(std::vector<double>(101,0),48000);
  check(silence.dominant_magnitude==0&&silence.centroid_hz==0);
  for(std::size_t size:{32768u,48000u,65536u}){
    std::vector<double> input(size);
    for(std::size_t i=0;i<size;++i)
      input[i]=std::sin(2*pi*123*static_cast<double>(i)/size);
    const auto s=spectral_summary(input,48000);
    check(near(s.dominant_hz,123.0*48000/size,1e-7));
    check(near(s.dominant_magnitude,size/2.0,1e-5*size));
    check(near(s.centroid_hz,s.dominant_hz,1e-3));
  }
  std::cout<<"audio analysis invariants OK; FFT radix-2 and Bluestein checked\\n";
}
