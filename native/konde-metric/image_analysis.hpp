#pragma once
#include "transport.hpp"
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <stdexcept>

namespace kongo_math {

struct ImageMetrics {
  double mean = 0;
  double contrast_stddev = 0;
  double min_value = 0;
  double max_value = 0;
  double sharpness = 0;
  double edge_density = 0;
  Vec2 intensity_centroid{0,0};
};

inline void require_image_grid(const ScalarGrid2D& image) {
  if(image.width==0||image.height==0||image.width>4096||image.height>4096)
    throw std::domain_error("invalid image grid");
  for(double v:image.values)
    if(!std::isfinite(v)) throw std::domain_error("non-finite image sample");
}

inline ImageMetrics analyze_image(
    const ScalarGrid2D& image,double edge_threshold=0.1) {
  require_image_grid(image);
  if(!std::isfinite(edge_threshold)||edge_threshold<0)
    throw std::domain_error("invalid edge threshold");

  ImageMetrics out;
  out.min_value=image.values.front();
  out.max_value=image.values.front();

  double sum=0;
  double weighted_x=0;
  double weighted_y=0;
  double weight_sum=0;
  for(std::size_t y=0;y<image.height;++y)for(std::size_t x=0;x<image.width;++x){
    const double v=image.at(x,y);
    sum+=v;
    out.min_value=std::min(out.min_value,v);
    out.max_value=std::max(out.max_value,v);
    const double w=std::abs(v);
    weighted_x+=static_cast<double>(x)*w;
    weighted_y+=static_cast<double>(y)*w;
    weight_sum+=w;
  }
  out.mean=sum/static_cast<double>(image.values.size());

  double variance=0;
  for(double v:image.values){
    const double d=v-out.mean;
    variance+=d*d;
  }
  out.contrast_stddev=std::sqrt(variance/static_cast<double>(image.values.size()));

  if(weight_sum>0)
    out.intensity_centroid={weighted_x/weight_sum,weighted_y/weight_sum};
  else
    out.intensity_centroid={
      (static_cast<double>(image.width)-1)/2.0,
      (static_cast<double>(image.height)-1)/2.0
    };

  double grad_energy=0;
  std::size_t edge_count=0;
  std::size_t interior_count=0;
  if(image.width>=3&&image.height>=3){
    for(std::size_t y=1;y+1<image.height;++y)for(std::size_t x=1;x+1<image.width;++x){
      const long ix=static_cast<long>(x),iy=static_cast<long>(y);
      const double gx=
        -sample_cell(image,ix-1,iy-1)+sample_cell(image,ix+1,iy-1)
        -2*sample_cell(image,ix-1,iy)+2*sample_cell(image,ix+1,iy)
        -sample_cell(image,ix-1,iy+1)+sample_cell(image,ix+1,iy+1);
      const double gy=
        -sample_cell(image,ix-1,iy-1)-2*sample_cell(image,ix,iy-1)-sample_cell(image,ix+1,iy-1)
        +sample_cell(image,ix-1,iy+1)+2*sample_cell(image,ix,iy+1)+sample_cell(image,ix+1,iy+1);
      const double mag=std::hypot(gx,gy);
      grad_energy+=mag*mag;
      if(mag>=edge_threshold)++edge_count;
      ++interior_count;
    }
  }
  out.sharpness=interior_count>0?grad_energy/static_cast<double>(interior_count):0;
  out.edge_density=interior_count>0?
    static_cast<double>(edge_count)/static_cast<double>(interior_count):0;
  return out;
}

inline double frame_difference(
    const ScalarGrid2D& a,const ScalarGrid2D& b) {
  require_image_grid(a);
  require_image_grid(b);
  if(a.width!=b.width||a.height!=b.height)
    throw std::domain_error("frame shape mismatch");
  double sum=0;
  for(std::size_t i=0;i<a.values.size();++i)
    sum+=std::abs(a.values[i]-b.values[i]);
  return sum/static_cast<double>(a.values.size());
}

inline Vec2 centroid_offset_from_center(const ScalarGrid2D& image) {
  const auto metrics=analyze_image(image);
  const Vec2 center{
    (static_cast<double>(image.width)-1)/2.0,
    (static_cast<double>(image.height)-1)/2.0
  };
  return metrics.intensity_centroid-center;
}


/** Contrast relative to a caller-supplied uniform background, not human saliency.
 * Coordinates are normalized pixel centers. No inference of artistic quality.
 */
struct VisualMassMetrics {
  double mean_contrast = 0;
  double occupied_fraction = 0;
  double left_fraction = 0;
  double top_fraction = 0;
  Vec2 centroid{0.5,0.5};
  bool has_mass = false;
};

inline VisualMassMetrics analyze_visual_mass(const ScalarGrid2D& image,
    double background, double threshold=0.1) {
  require_image_grid(image);
  if(image.values.size()!=image.width*image.height ||
     !std::isfinite(background)||background<0||background>1||
     !std::isfinite(threshold)||threshold<=0||threshold>1)
    throw std::domain_error("invalid visual mass input");
  VisualMassMetrics out;
  double mass=0,wx=0,wy=0,left=0,top=0;
  std::size_t occupied=0;
  for(std::size_t y=0;y<image.height;++y)for(std::size_t x=0;x<image.width;++x){
    const double v=image.at(x,y);
    if(v<0||v>1)throw std::domain_error("non-normalized image");
    const double w=std::abs(v-background);
    const double nx=(x+0.5)/image.width,ny=(y+0.5)/image.height;
    mass+=w;wx+=w*nx;wy+=w*ny;
    left+=w*(nx<0.5?1:nx==0.5?0.5:0);
    top+=w*(ny<0.5?1:ny==0.5?0.5:0);
    if(w>=threshold)++occupied;
  }
  out.mean_contrast=mass/image.values.size();
  out.occupied_fraction=static_cast<double>(occupied)/image.values.size();
  if(mass>0){
    out.has_mass=true;out.centroid={wx/mass,wy/mass};
    out.left_fraction=left/mass;out.top_fraction=top/mass;
  }
  return out;
}

} // namespace kongo_math
