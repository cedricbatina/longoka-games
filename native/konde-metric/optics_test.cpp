#include "optics.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Point a,Point b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("optics invariant failed");}

int main(){
  auto ray=make_ray({1,2},{3,4});
  check(near(norm(ray.direction),1));
  check(near(ray_point(ray,5),{4,6}));

  auto reflected=reflect_direction({1,-1},{0,1});
  check(near(reflected,unit(Point{1,1})));
  check(near(dot(reflected,{0,1}),-dot(unit(Point{1,-1}),{0,1})));

  auto straight=refract_direction({0,-1},{0,1},1.0,1.5);
  check(straight && near(*straight,{0,-1}));

  const double theta=std::acos(-1.0)/6.0;
  auto refracted=refract_direction({std::sin(theta),-std::cos(theta)},{0,1},1.0,1.5);
  check(refracted.has_value());
  const double sin_out=std::abs(refracted->x);
  check(near(1.0*std::sin(theta),1.5*sin_out,1e-9));

  auto tir=refract_direction({std::sqrt(3.0)/2.0,-0.5},{0,1},1.5,1.0);
  check(!tir.has_value());

  check(near(schlick_reflectance(1.0,1.0,1.5),0.04,1e-12));
  check(schlick_reflectance(0.0,1.0,1.5)>0.99);

  check(near(beer_lambert(10,0,50),10));
  check(near(beer_lambert(10,std::log(2.0),1),5));

  bool rejected=false;
  try{refract_direction({0,-1},{0,1},0,1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{ray_point(ray,-1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"optics invariants OK\n";
}
