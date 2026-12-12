#include "transport.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("transport invariant failed");}

int main(){
  ScalarGrid2D plane(3,3);
  for(std::size_t y=0;y<3;++y)for(std::size_t x=0;x<3;++x)
    plane.at(x,y)=2.0*x+3.0*y;
  check(near(gradient(plane,1,1),{2,3}));
  check(near(diffusive_flux({2,3},0.5),{-1,-1.5}));
  check(near(sample_bilinear(plane,0.5,0.5),2.5));

  ScalarGrid2D pulse(5,5);
  pulse.at(2,2)=1;
  auto spread=diffusion_step(pulse,1,0.25,1,Boundary2D::Periodic);
  check(near(spread.at(2,2),0));
  check(near(spread.at(1,2),0.25));
  check(near(spread.at(3,2),0.25));
  check(near(spread.at(2,1),0.25));
  check(near(spread.at(2,3),0.25));
  check(near(total_scalar(pulse),total_scalar(spread)));

  ScalarGrid2D edge(2,2);
  edge.at(0,0)=4;
  check(near(sample_cell(edge,-1,0,Boundary2D::Clamp),4));
  check(near(sample_cell(edge,-1,0,Boundary2D::FixedZero),0));
  check(near(sample_cell(edge,-2,0,Boundary2D::Periodic),4));

  bool rejected=false;
  try{diffusion_step(pulse,1,0.251);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{gradient(plane,1,1,0);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"transport diffusion invariants OK\n";
}
