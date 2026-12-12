#pragma once
#include "automata.hpp"
#include "fluids.hpp"
#include "growth.hpp"
#include "optics.hpp"
#include "stochastic.hpp"
#include <cstdint>
#include <stdexcept>
#include <vector>

namespace kongo_math {

struct CompositionSpec {
  std::uint64_t seed;
  Branch trunk;
  double branch_angle;
  double branch_scale;
  int growth_depth;
  int walk_steps;
  double walk_step;
  double diffusion;
  double diffusion_dt;
};

struct CompositionFrame {
  std::vector<Branch> branches;
  std::vector<Vec2> walk;
  ScalarGrid2D scalar;
  VectorGrid2D flow;
  double center_vorticity;
};

inline CompositionFrame compose(const CompositionSpec& spec) {
  if(spec.growth_depth<0||spec.growth_depth>10||
     spec.walk_steps<0||spec.walk_steps>10000||
     !std::isfinite(spec.walk_step)||spec.walk_step<0||
     !std::isfinite(spec.diffusion)||spec.diffusion<0||
     !std::isfinite(spec.diffusion_dt)||spec.diffusion_dt<0)
    throw std::domain_error("invalid composition spec");

  CompositionFrame out{
    grow(spec.trunk,spec.branch_angle,spec.branch_scale,spec.growth_depth),
    lattice_walk(spec.seed,static_cast<std::size_t>(spec.walk_steps),spec.trunk.end,spec.walk_step),
    ScalarGrid2D(33,33),
    VectorGrid2D(33,33),
    0
  };

  const Point center{16,16};
  for(std::size_t y=0;y<33;++y)for(std::size_t x=0;x<33;++x){
    const Vec2 p{static_cast<double>(x),static_cast<double>(y)};
    const Vec2 d=p-center;
    out.flow.at(x,y)={-d.y*0.05,d.x*0.05};
  }

  for(const Vec2& p:out.walk){
    const long x=static_cast<long>(std::llround(center.x+p.x-spec.trunk.end.x));
    const long y=static_cast<long>(std::llround(center.y+p.y-spec.trunk.end.y));
    if(x>=0&&y>=0&&x<33&&y<33)
      out.scalar.at(static_cast<std::size_t>(x),static_cast<std::size_t>(y))=1.0;
  }

  if(spec.diffusion>0&&spec.diffusion_dt>0)
    out.scalar=diffusion_step(out.scalar,spec.diffusion,spec.diffusion_dt,1,Boundary2D::Clamp);

  out.scalar=advect_scalar(out.scalar,out.flow,0.25,1,Boundary2D::Clamp);
  out.center_vorticity=vorticity(out.flow,16,16);
  return out;
}

} // namespace kongo_math
