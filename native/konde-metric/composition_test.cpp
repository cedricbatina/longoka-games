#include "composition.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("composition invariant failed");}

static CompositionSpec spec(std::uint64_t seed){
  return {seed,{{0,0},{0,2}},std::acos(-1.0)/6.0,0.7,3,64,0.5,0.1,0.25};
}

int main(){
  const auto a=compose(spec(42));
  const auto b=compose(spec(42));
  const auto c=compose(spec(43));

  check(a.branches.size()==15);
  check(a.walk.size()==65);
  check(b.walk.size()==a.walk.size());
  for(std::size_t i=0;i<a.walk.size();++i)check(near(a.walk[i],b.walk[i]));
  bool differs=false;
  for(std::size_t i=0;i<a.walk.size();++i)
    if(!near(a.walk[i],c.walk[i])){differs=true;break;}
  check(differs);

  check(a.scalar.width==33&&a.scalar.height==33);
  check(a.flow.width==33&&a.flow.height==33);
  check(near(a.center_vorticity,0.1,1e-12));
  check(total_scalar(a.scalar)>0);

  bool rejected=false;
  auto bad=spec(1);bad.growth_depth=11;
  try{compose(bad);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"composition invariants OK\n";
}
