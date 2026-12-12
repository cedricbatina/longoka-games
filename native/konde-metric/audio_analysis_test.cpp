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
  try{spectral_summary(std::vector<double>(4097,0),sr);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"audio analysis invariants OK\n";
}
