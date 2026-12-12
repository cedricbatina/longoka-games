#include "composition.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("composition invariant failed");}

int main(){
  const auto organic42=preset(CompositionPreset::Organic,42);
  const auto organic42b=preset(CompositionPreset::Organic,42);
  const auto organic43=preset(CompositionPreset::Organic,43);
  const auto a=compose(organic42);
  const auto b=compose(organic42b);
  const auto c=compose(organic43);

  check(a.branches.size()==31);
  check(a.walk.size()==97);
  check(a.scalar.width==33&&a.scalar.height==33);
  for(std::size_t i=0;i<a.walk.size();++i)check(near(a.walk[i],b.walk[i]));
  bool differs=false;
  for(std::size_t i=0;i<a.walk.size();++i)
    if(!near(a.walk[i],c.walk[i])){differs=true;break;}
  check(differs);

  const auto propagation=compose(preset(CompositionPreset::Propagation,7));
  check(total_scalar(propagation.scalar)>0);

  const auto flow=compose(preset(CompositionPreset::Flow,9));
  check(near(flow.center_vorticity,0.1,1e-12));
  check(total_scalar(flow.scalar)>0);

  CompositionRecipe custom;
  custom.seed=123;
  custom.trunk={{0,0},{1,0}};
  custom.walk_steps=8;
  custom.walk_step=1;
  custom.operations={CompositionOp::RandomWalk,CompositionOp::DepositWalk};
  const auto customFrame=compose(custom);
  check(customFrame.walk.size()==9);
  check(total_scalar(customFrame.scalar)>0);

  CompositionRecipe reordered=custom;
  reordered.operations={CompositionOp::DepositWalk,CompositionOp::RandomWalk};
  const auto reorderedFrame=compose(reordered);
  check(total_scalar(reorderedFrame.scalar)==0);
  check(reorderedFrame.walk.size()==9);

  bool rejected=false;
  auto bad=custom;bad.operations.assign(65,CompositionOp::RandomWalk);
  try{compose(bad);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"composition recipe invariants OK\n";
}
