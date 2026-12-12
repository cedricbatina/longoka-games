#pragma once
#include "vector2.hpp"
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <stdexcept>
#include <vector>

namespace kongo_math {

enum class Boundary2D { Clamp, Periodic, FixedZero };

struct ScalarGrid2D {
  std::size_t width;
  std::size_t height;
  std::vector<double> values;

  ScalarGrid2D(std::size_t w,std::size_t h,double initial=0)
      : width(w),height(h),values(w*h,initial) {
    if(w==0||h==0||!std::isfinite(initial))throw std::domain_error("invalid grid");
  }

  double& at(std::size_t x,std::size_t y){return values[y*width+x];}
  double at(std::size_t x,std::size_t y) const{return values[y*width+x];}
};

inline long wrap_index(long i,long n){
  const long r=i%n;
  return r<0?r+n:r;
}

inline double sample_cell(
    const ScalarGrid2D& g,long x,long y,Boundary2D boundary=Boundary2D::Clamp) {
  if(boundary==Boundary2D::Periodic)
    return g.at(static_cast<std::size_t>(wrap_index(x,g.width)),
                static_cast<std::size_t>(wrap_index(y,g.height)));
  if(x<0||y<0||x>=static_cast<long>(g.width)||y>=static_cast<long>(g.height)){
    if(boundary==Boundary2D::FixedZero)return 0;
    x=std::clamp<long>(x,0,static_cast<long>(g.width)-1);
    y=std::clamp<long>(y,0,static_cast<long>(g.height)-1);
  }
  return g.at(static_cast<std::size_t>(x),static_cast<std::size_t>(y));
}

inline double sample_bilinear(
    const ScalarGrid2D& g,double x,double y,Boundary2D boundary=Boundary2D::Clamp) {
  if(!std::isfinite(x)||!std::isfinite(y))throw std::domain_error("invalid sample point");
  const long x0=static_cast<long>(std::floor(x)),y0=static_cast<long>(std::floor(y));
  const double tx=x-x0,ty=y-y0;
  const double a=sample_cell(g,x0,y0,boundary);
  const double b=sample_cell(g,x0+1,y0,boundary);
  const double c=sample_cell(g,x0,y0+1,boundary);
  const double d=sample_cell(g,x0+1,y0+1,boundary);
  return (a*(1-tx)+b*tx)*(1-ty)+(c*(1-tx)+d*tx)*ty;
}

inline Vec2 gradient(
    const ScalarGrid2D& g,long x,long y,double spacing=1,
    Boundary2D boundary=Boundary2D::Clamp) {
  if(!std::isfinite(spacing)||spacing<=0)throw std::domain_error("invalid spacing");
  return {
    (sample_cell(g,x+1,y,boundary)-sample_cell(g,x-1,y,boundary))/(2*spacing),
    (sample_cell(g,x,y+1,boundary)-sample_cell(g,x,y-1,boundary))/(2*spacing)
  };
}

inline Vec2 diffusive_flux(Vec2 grad,double diffusivity) {
  if(!std::isfinite(diffusivity)||diffusivity<0)throw std::domain_error("invalid diffusivity");
  return grad*(-diffusivity);
}

inline ScalarGrid2D diffusion_step(
    const ScalarGrid2D& g,double diffusivity,double dt,double spacing=1,
    Boundary2D boundary=Boundary2D::Clamp) {
  if(!std::isfinite(diffusivity)||diffusivity<0||
     !std::isfinite(dt)||dt<0||!std::isfinite(spacing)||spacing<=0)
    throw std::domain_error("invalid diffusion parameters");
  const double r=diffusivity*dt/(spacing*spacing);
  if(r>0.25)throw std::domain_error("unstable explicit diffusion step");

  ScalarGrid2D out(g.width,g.height);
  for(std::size_t y=0;y<g.height;++y)for(std::size_t x=0;x<g.width;++x){
    const long ix=static_cast<long>(x),iy=static_cast<long>(y);
    const double center=g.at(x,y);
    const double lap=
      sample_cell(g,ix-1,iy,boundary)+sample_cell(g,ix+1,iy,boundary)+
      sample_cell(g,ix,iy-1,boundary)+sample_cell(g,ix,iy+1,boundary)-4*center;
    out.at(x,y)=center+r*lap;
  }
  return out;
}

inline double total_scalar(const ScalarGrid2D& g){
  double total=0;
  for(double v:g.values){
    if(!std::isfinite(v))throw std::domain_error("non-finite grid");
    total+=v;
  }
  return total;
}

} // namespace kongo_math
