#include "fluids.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("fluids invariant failed");}

int main(){
  VectorGrid2D constant(5,5,{2,0});
  check(near(max_speed(constant),2));
  check(near(courant_number(constant,0.25,1),0.5));
  check(near(divergence(constant,2,2),0));
  check(near(vorticity(constant,2,2),0));

  VectorGrid2D expansion(5,5);
  for(std::size_t y=0;y<5;++y)for(std::size_t x=0;x<5;++x)
    expansion.at(x,y)={static_cast<double>(x),static_cast<double>(y)};
  check(near(divergence(expansion,2,2),2));
  check(near(vorticity(expansion,2,2),0));

  VectorGrid2D rotation(5,5);
  for(std::size_t y=0;y<5;++y)for(std::size_t x=0;x<5;++x){
    const double px=static_cast<double>(x)-2;
    const double py=static_cast<double>(y)-2;
    rotation.at(x,y)={-py,px};
  }
  check(near(divergence(rotation,2,2),0));
  check(near(vorticity(rotation,2,2),2));

  ScalarGrid2D ramp(5,3);
  for(std::size_t y=0;y<3;++y)for(std::size_t x=0;x<5;++x)
    ramp.at(x,y)=static_cast<double>(x);
  VectorGrid2D rightward(5,3,{2,0});
  auto shifted=advect_scalar(ramp,rightward,0.5,1,Boundary2D::Clamp);
  check(near(shifted.at(3,1),2));
  check(near(shifted.at(0,1),0));

  VectorGrid2D zero(3,3,{0,0});
  auto same=advect_velocity(zero,10);
  for(auto v:same.values)check(near(v,{0,0}));

  bool rejected=false;
  try{VectorGrid2D bad(257,1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{ScalarGrid2D s(2,2);VectorGrid2D v(3,2);advect_scalar(s,v,1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{courant_number(constant,-1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"fluid invariants OK\n";
}
