#include "fields.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;
static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("field invariant failed");}
int main(){
  check(near(spring_acceleration({2,-3},4,2),{-4,6}));

  auto g=inverse_square_acceleration({0,0},{3,4},25);
  check(near(norm(g),1));
  check(near(g,{0.6,0.8}));

  auto s=step_constant_acceleration({{0,0},{2,0}},{0,3},4);
  check(near(s.position,{8,24}));
  check(near(s.velocity,{2,12}));

  Body2D z{{1,0},{0,1}};
  auto vv=velocity_verlet(z,{-1,0},{-1,0},0.1);
  check(near(vv.position,{0.995,0.1}));
  check(near(vv.velocity,{-0.1,1}));

  const double e0=oscillator_energy({1,0},{0,0},1,1);
  const double eQuarter=oscillator_energy({0,0},{0,1},1,1);
  check(near(e0,eQuarter));

  auto soft=inverse_square_acceleration({0,0},{0,0},2,0.5);
  check(near(soft,{0,0}));

  bool rejected=false;
  try{inverse_square_acceleration({0,0},{0,0},1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{spring_acceleration({1,0},1,0);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{step_constant_acceleration({{0,0},{0,0}},{0,0},-1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"field and trajectory invariants OK\n";
}
