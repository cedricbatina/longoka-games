#pragma once
#include "automata.hpp"
#include "fluids.hpp"
#include "growth.hpp"
#include "stochastic.hpp"
#include <cstdint>
#include <stdexcept>
#include <vector>

namespace kongo_math {

enum class CompositionOp {
  Growth,
  RandomWalk,
  DepositWalk,
  DiffuseScalar,
  SwirlFlow,
  AdvectScalar,
  PropagateAutomata
};

enum class CompositionPreset {
  Organic,
  Propagation,
  Flow
};

struct CompositionRecipe {
  std::uint64_t seed = 0;
  Branch trunk{{0,0},{0,1}};
  double branch_angle = 0;
  double branch_scale = 0.7;
  int growth_depth = 0;
  int walk_steps = 0;
  double walk_step = 1;
  double diffusion = 0;
  double diffusion_dt = 0;
  double swirl_strength = 0.05;
  double advection_dt = 0.25;
  int propagation_steps = 0;
  int propagation_threshold = 1;
  Neighborhood neighborhood = Neighborhood::VonNeumann;
  Boundary2D boundary = Boundary2D::Clamp;
  std::vector<CompositionOp> operations;
};

struct CompositionFrame {
  std::vector<Branch> branches;
  std::vector<Vec2> walk;
  ScalarGrid2D scalar{33,33};
  VectorGrid2D flow{33,33};
  double center_vorticity = 0;
};

inline void validate_recipe(const CompositionRecipe& recipe) {
  if(recipe.growth_depth<0||recipe.growth_depth>10||
     recipe.walk_steps<0||recipe.walk_steps>10000||
     !std::isfinite(recipe.walk_step)||recipe.walk_step<0||
     !std::isfinite(recipe.diffusion)||recipe.diffusion<0||
     !std::isfinite(recipe.diffusion_dt)||recipe.diffusion_dt<0||
     !std::isfinite(recipe.swirl_strength)||
     !std::isfinite(recipe.advection_dt)||recipe.advection_dt<0||
     recipe.propagation_steps<0||recipe.propagation_steps>4096||
     recipe.propagation_threshold<0||recipe.propagation_threshold>8)
    throw std::domain_error("invalid composition recipe");
  if(recipe.operations.size()>64)throw std::domain_error("composition recipe too long");
}

inline void deposit_walk(CompositionFrame& frame,const CompositionRecipe& recipe) {
  const Point center{16,16};
  for(const Vec2& p:frame.walk){
    const long x=static_cast<long>(std::llround(center.x+p.x-recipe.trunk.end.x));
    const long y=static_cast<long>(std::llround(center.y+p.y-recipe.trunk.end.y));
    if(x>=0&&y>=0&&x<33&&y<33)
      frame.scalar.at(static_cast<std::size_t>(x),static_cast<std::size_t>(y))=1.0;
  }
}

inline void build_swirl(CompositionFrame& frame,double strength) {
  const Point center{16,16};
  for(std::size_t y=0;y<33;++y)for(std::size_t x=0;x<33;++x){
    const Vec2 p{static_cast<double>(x),static_cast<double>(y)};
    const Vec2 d=p-center;
    frame.flow.at(x,y)={-d.y*strength,d.x*strength};
  }
  frame.center_vorticity=vorticity(frame.flow,16,16);
}

inline CompositionFrame compose(const CompositionRecipe& recipe) {
  validate_recipe(recipe);
  CompositionFrame frame;
  for(CompositionOp op:recipe.operations){
    switch(op){
      case CompositionOp::Growth:
        frame.branches=grow(recipe.trunk,recipe.branch_angle,recipe.branch_scale,recipe.growth_depth);
        break;
      case CompositionOp::RandomWalk:
        frame.walk=lattice_walk(recipe.seed,static_cast<std::size_t>(recipe.walk_steps),
                                recipe.trunk.end,recipe.walk_step);
        break;
      case CompositionOp::DepositWalk:
        deposit_walk(frame,recipe);
        break;
      case CompositionOp::DiffuseScalar:
        frame.scalar=diffusion_step(frame.scalar,recipe.diffusion,recipe.diffusion_dt,1,recipe.boundary);
        break;
      case CompositionOp::SwirlFlow:
        build_swirl(frame,recipe.swirl_strength);
        break;
      case CompositionOp::AdvectScalar:
        frame.scalar=advect_scalar(frame.scalar,frame.flow,recipe.advection_dt,1,recipe.boundary);
        break;
      case CompositionOp::PropagateAutomata:
        frame.scalar=propagate(frame.scalar,recipe.neighborhood,recipe.propagation_steps,
                               recipe.propagation_threshold,recipe.boundary);
        break;
    }
  }
  return frame;
}

inline CompositionRecipe preset(CompositionPreset preset_id,std::uint64_t seed) {
  CompositionRecipe r;
  r.seed=seed;
  r.trunk={{0,0},{0,2}};
  switch(preset_id){
    case CompositionPreset::Organic:
      r.branch_angle=std::acos(-1.0)/6.0;
      r.branch_scale=0.72;
      r.growth_depth=4;
      r.walk_steps=96;
      r.walk_step=0.4;
      r.diffusion=0.08;
      r.diffusion_dt=0.25;
      r.operations={CompositionOp::Growth,CompositionOp::RandomWalk,CompositionOp::DepositWalk,
                    CompositionOp::DiffuseScalar};
      break;
    case CompositionPreset::Propagation:
      r.walk_steps=32;
      r.walk_step=1.0;
      r.propagation_steps=4;
      r.propagation_threshold=1;
      r.boundary=Boundary2D::FixedZero;
      r.operations={CompositionOp::RandomWalk,CompositionOp::DepositWalk,
                    CompositionOp::PropagateAutomata};
      break;
    case CompositionPreset::Flow:
      r.walk_steps=64;
      r.walk_step=0.5;
      r.swirl_strength=0.05;
      r.advection_dt=0.25;
      r.operations={CompositionOp::RandomWalk,CompositionOp::DepositWalk,
                    CompositionOp::SwirlFlow,CompositionOp::AdvectScalar};
      break;
  }
  return r;
}

} // namespace kongo_math
