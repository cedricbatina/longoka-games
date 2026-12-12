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
    if(argc!=2) throw std::domain_error("usage: media_metrics audio|image; stdin: rate count samples OR width height pixels");
    const std::string mode=argv[1];
    std::cout<<std::setprecision(17);
    auto sample=[](double lo,double hi){
      double v;
      if(!(std::cin>>v)||!std::isfinite(v)||v<lo||v>hi) throw std::domain_error("invalid normalized sample");
      return v;
    };
    if(mode=="audio"){
      unsigned rate=0; std::size_t n=0;
      if(!(std::cin>>rate>>n)||rate<8000||rate>192000||n==0||n>1000000) throw std::domain_error("invalid audio header");
      std::vector<double> samples(n);
      for(auto& v:samples)v=sample(-1,1);
      std::string extra;if(std::cin>>extra)throw std::domain_error("trailing input");
      const auto m=analyze_audio(samples);
      std::cout<<"{\"schema_version\":\"native-media-metrics.v1\",\"audio\":{\"sample_rate\":"<<rate<<",\"sample_count\":"<<n<<",\"peak\":"<<m.peak<<",\"rms\":"<<m.rms<<",\"mean_absolute\":"<<m.mean_absolute<<",\"crest_factor\":"<<m.crest_factor<<",\"zero_crossing_rate\":"<<m.zero_crossing_rate<<"}}\n";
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
