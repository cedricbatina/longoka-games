#pragma once
#include "transport.hpp"
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <stdexcept>
#include <vector>

namespace kongo_math {

struct VectorGrid2D {
  std::size_t width;
  std::size_t height;
  std::vector<Vec2> values;

  VectorGrid2D(std::size_t w,std::size_t h,Vec2 initial={0,0})
      : width(w),height(h),values(w*h,initial) {
    if(w==0||h==0||w>256||h>256||
       !std::isfinite(initial.x)||!std::isfinite(initial.y))
      throw std::domain_error("invalid vector grid");
  }

  Vec2& at(std::size_t x,std::size_t y){return values[y*width+x];}
  Vec2 at(std::size_t x,std::size_t y) const{return values[y*width+x];}
};

inline Vec2 sample_vector_cell(
    const VectorGrid2D& g,long x,long y,Boundary2D boundary=Boundary2D::Clamp) {
  if(boundary==Boundary2D::Periodic)
    return g.at(static_cast<std::size_t>(wrap_index(x,g.width)),
                static_cast<std::size_t>(wrap_index(y,g.height)));
  if(x<0||y<0||x>=static_cast<long>(g.width)||y>=static_cast<long>(g.height)){
    if(boundary==Boundary2D::FixedZero)return {0,0};
    x=std::clamp<long>(x,0,static_cast<long>(g.width)-1);
    y=std::clamp<long>(y,0,static_cast<long>(g.height)-1);
  }
  return g.at(static_cast<std::size_t>(x),static_cast<std::size_t>(y));
}

inline Vec2 sample_vector_bilinear(
    const VectorGrid2D& g,double x,double y,Boundary2D boundary=Boundary2D::Clamp) {
  if(!std::isfinite(x)||!std::isfinite(y))
    throw std::domain_error("invalid vector sample point");
  const long x0=static_cast<long>(std::floor(x)),y0=static_cast<long>(std::floor(y));
  const double tx=x-x0,ty=y-y0;
  const Vec2 a=sample_vector_cell(g,x0,y0,boundary);
  const Vec2 b=sample_vector_cell(g,x0+1,y0,boundary);
  const Vec2 c=sample_vector_cell(g,x0,y0+1,boundary);
  const Vec2 d=sample_vector_cell(g,x0+1,y0+1,boundary);
  return (a*(1-tx)+b*tx)*(1-ty)+(c*(1-tx)+d*tx)*ty;
}

inline double divergence(
    const VectorGrid2D& velocity,long x,long y,double spacing=1,
    Boundary2D boundary=Boundary2D::Clamp) {
  if(!std::isfinite(spacing)||spacing<=0)throw std::domain_error("invalid spacing");
  const Vec2 left=sample_vector_cell(velocity,x-1,y,boundary);
  const Vec2 right=sample_vector_cell(velocity,x+1,y,boundary);
  const Vec2 down=sample_vector_cell(velocity,x,y-1,boundary);
  const Vec2 up=sample_vector_cell(velocity,x,y+1,boundary);
  return (right.x-left.x+up.y-down.y)/(2*spacing);
}

inline double vorticity(
    const VectorGrid2D& velocity,long x,long y,double spacing=1,
    Boundary2D boundary=Boundary2D::Clamp) {
  if(!std::isfinite(spacing)||spacing<=0)throw std::domain_error("invalid spacing");
  const Vec2 left=sample_vector_cell(velocity,x-1,y,boundary);
  const Vec2 right=sample_vector_cell(velocity,x+1,y,boundary);
  const Vec2 down=sample_vector_cell(velocity,x,y-1,boundary);
  const Vec2 up=sample_vector_cell(velocity,x,y+1,boundary);
  return ((right.y-left.y)-(up.x-down.x))/(2*spacing);
}

// Semi-Lagrangian backtrace. Stable for arbitrary finite dt; not mass-conservative.
inline ScalarGrid2D advect_scalar(
    const ScalarGrid2D& scalar,const VectorGrid2D& velocity,double dt,double spacing=1,
    Boundary2D boundary=Boundary2D::Clamp) {
  if(scalar.width!=velocity.width||scalar.height!=velocity.height)
    throw std::domain_error("grid shape mismatch");
  if(!std::isfinite(dt)||dt<0||!std::isfinite(spacing)||spacing<=0)
    throw std::domain_error("invalid advection parameters");
  ScalarGrid2D out(scalar.width,scalar.height);
  for(std::size_t y=0;y<scalar.height;++y)for(std::size_t x=0;x<scalar.width;++x){
    const Vec2 v=velocity.at(x,y);
    if(!std::isfinite(v.x)||!std::isfinite(v.y))
      throw std::domain_error("non-finite velocity");
    const double sx=static_cast<double>(x)-v.x*dt/spacing;
    const double sy=static_cast<double>(y)-v.y*dt/spacing;
    out.at(x,y)=sample_bilinear(scalar,sx,sy,boundary);
  }
  return out;
}

inline VectorGrid2D advect_velocity(
    const VectorGrid2D& velocity,double dt,double spacing=1,
    Boundary2D boundary=Boundary2D::Clamp) {
  if(!std::isfinite(dt)||dt<0||!std::isfinite(spacing)||spacing<=0)
    throw std::domain_error("invalid velocity advection parameters");
  VectorGrid2D out(velocity.width,velocity.height);
  for(std::size_t y=0;y<velocity.height;++y)for(std::size_t x=0;x<velocity.width;++x){
    const Vec2 v=velocity.at(x,y);
    if(!std::isfinite(v.x)||!std::isfinite(v.y))
      throw std::domain_error("non-finite velocity");
    const double sx=static_cast<double>(x)-v.x*dt/spacing;
    const double sy=static_cast<double>(y)-v.y*dt/spacing;
    out.at(x,y)=sample_vector_bilinear(velocity,sx,sy,boundary);
  }
  return out;
}

inline double max_speed(const VectorGrid2D& velocity) {
  double maximum=0;
  for(Vec2 v:velocity.values){
    if(!std::isfinite(v.x)||!std::isfinite(v.y))
      throw std::domain_error("non-finite velocity");
    maximum=std::max(maximum,norm(v));
  }
  return maximum;
}

inline double courant_number(const VectorGrid2D& velocity,double dt,double spacing=1) {
  if(!std::isfinite(dt)||dt<0||!std::isfinite(spacing)||spacing<=0)
    throw std::domain_error("invalid courant parameters");
  return max_speed(velocity)*dt/spacing;
}

} // namespace kongo_math
