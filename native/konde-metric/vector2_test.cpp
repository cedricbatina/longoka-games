#include "geometry_construction.hpp"
#include "fields.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
#include <type_traits>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("vector2 invariant failed");}

int main(){
  static_assert(std::is_same<Point,Vec2>::value,"Point must remain API-compatible alias");
  Point p{3,4};
  Vec2 v{1,2};
  check(near(norm(p),5));
  check(near(p+v,{4,6}));
  check(near(2.0*v,{2,4}));
  check(near(v/2.0,{0.5,1.0}));
  check(near(dot(p,v),11));
  check(near(cross(p,v),2));
  check(near(distance(p,v),std::sqrt(8.0)));
  check(near(unit(Point{0,5}),{0,1}));

  auto a=spring_acceleration(v,2,1);
  check(near(a,{-2,-4}));

  bool rejected=false;
  try{auto x=v/0.0;(void)x;}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  std::cout<<"shared spatial invariants OK\n";
}
