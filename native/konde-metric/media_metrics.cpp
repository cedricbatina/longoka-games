#include "audio_analysis.hpp"
#include "image_analysis.hpp"
#include <iostream>
#include <iomanip>
#include <locale>
#include <string>

using namespace kongo_math;
int main(int argc,char** argv){
  try {
    std::cin.imbue(std::locale::classic());
    std::cout.imbue(std::locale::classic());
    if(argc!=2) throw std::domain_error("usage: media_metrics audio|audio-spectrum|image|visual-mass; stdin: rate count samples OR width height pixels");
    const std::string mode=argv[1];
    std::cout<<std::setprecision(17);
    auto sample=[](double lo,double hi){
      double v;
      if(!(std::cin>>v)||!std::isfinite(v)||v<lo||v>hi) throw std::domain_error("invalid normalized sample");
      return v;
    };
    if(mode=="audio"||mode=="audio-spectrum"){
      unsigned rate=0; std::size_t n=0;
      if(!(std::cin>>rate>>n)||rate<8000||rate>192000||n==0||n>1000000) throw std::domain_error("invalid audio header");
      if(mode=="audio-spectrum"&&n>65536)throw std::domain_error("spectral frame exceeds 65536 samples");
      std::vector<double> samples(n);
      for(auto& v:samples)v=sample(-1,1);
      std::string extra;if(std::cin>>extra)throw std::domain_error("trailing input");
      const auto m=analyze_audio(samples);
      std::cout<<"{\"schema_version\":\"native-media-metrics."<<(mode=="audio-spectrum"?"v2":"v1")<<"\",\"audio\":{\"sample_rate\":"<<rate<<",\"sample_count\":"<<n<<",\"peak\":"<<m.peak<<",\"rms\":"<<m.rms<<",\"mean_absolute\":"<<m.mean_absolute<<",\"crest_factor\":"<<m.crest_factor<<",\"zero_crossing_rate\":"<<m.zero_crossing_rate;
      if(mode=="audio-spectrum"){
        const auto spec=spectral_summary(samples,rate);
        const std::size_t block=std::max<std::size_t>(1,rate/100);
        const auto rms=block_rms(samples,block);
        const auto onset=onset_strength(samples,block);
        std::cout<<",\"dominant_hz\":"<<spec.dominant_hz<<",\"centroid_hz\":"<<spec.centroid_hz
                 <<",\"dominant_magnitude\":"<<spec.dominant_magnitude<<",\"block_samples\":"<<block;
        auto array=[&](const char* key,const std::vector<double>& values){
          std::cout<<",\""<<key<<"\":[";
          for(std::size_t i=0;i<values.size();++i){if(i)std::cout<<',';std::cout<<values[i];}
          std::cout<<']';
        };
        array("block_rms",rms);array("onset_strength",onset);
      }
      std::cout<<"}}\n";
    }else if(mode=="visual-mass"){
      std::size_t w=0,h=0;
      if(!(std::cin>>w>>h)||w<1||h<1||w>4096||h>4096)throw std::domain_error("invalid image header");
      const double background=sample(0,1),threshold=sample(0,1);
      ScalarGrid2D grid(w,h);
      for(auto& v:grid.values)v=sample(0,1);
      std::string extra;if(std::cin>>extra)throw std::domain_error("trailing input");
      const auto m=analyze_visual_mass(grid,background,threshold);
      std::cout<<"{\"schema_version\":\"native-visual-mass.v1\",\"has_mass\":"<<(m.has_mass?"true":"false")
        <<",\"mean_contrast\":"<<m.mean_contrast<<",\"occupied_fraction\":"<<m.occupied_fraction
        <<",\"left_fraction\":"<<m.left_fraction<<",\"top_fraction\":"<<m.top_fraction
        <<",\"centroid_x\":"<<m.centroid.x<<",\"centroid_y\":"<<m.centroid.y<<"}\n";
    }else if(mode=="image"){
      std::size_t w=0,h=0;
      if(!(std::cin>>w>>h)||w<3||h<3||w>4096||h>4096)throw std::domain_error("invalid image header");
      ScalarGrid2D grid(w,h);
      for(auto& v:grid.values)v=sample(0,1);
      std::string extra;if(std::cin>>extra)throw std::domain_error("trailing input");
      const auto m=analyze_image(grid);
      std::cout<<"{\"schema_version\":\"native-media-metrics.v1\",\"image\":{\"width\":"<<w<<",\"height\":"<<h<<",\"mean\":"<<m.mean<<",\"contrast_stddev\":"<<m.contrast_stddev<<",\"sharpness\":"<<m.sharpness<<",\"edge_density\":"<<m.edge_density<<"}}\n";
    }else throw std::domain_error("unknown mode");
    return 0;
  }catch(const std::exception& e){std::cerr<<e.what()<<'\n';return 2;}
}
