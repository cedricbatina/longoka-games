#include "dynamics.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static void check(bool ok){if(!ok)throw std::runtime_error("dynamics invariant failed");}

int main(){
  Motion1D s{0,2};
  auto a=advance(s,3,4);
  check(near(a.position,32));
  check(near(a.velocity,14));

  auto stopped=advance({5,0},0,7);
  check(near(stopped.position,5)&&near(stopped.velocity,0));

  auto kicked=apply_impulse({0,1},6,3);
  check(near(kicked.velocity,3));

  auto damped=damp_velocity({0,10},std::log(2.0),1);
  check(near(damped.velocity,5));

  check(near(lerp(10,30,0.25),15));
  check(near(smoothstep(0),0));
  check(near(smoothstep(0.5),0.5));
  check(near(smoothstep(1),1));

  const double m1=2,v1=3,m2=5,v2=-1;
  const double p0=momentum(m1,v1)+momentum(m2,v2);
  const double e0=kinetic_energy(m1,v1)+kinetic_energy(m2,v2);
  auto c=elastic_collision(m1,v1,m2,v2);
  const double p1=momentum(m1,c.v1)+momentum(m2,c.v2);
  const double e1=kinetic_energy(m1,c.v1)+kinetic_energy(m2,c.v2);
  check(near(p0,p1));
  check(near(e0,e1));

  auto equal=elastic_collision(1,4,1,-2);
  check(near(equal.v1,-2)&&near(equal.v2,4));

  bool rejected=false;
  try{apply_impulse({0,0},1,0);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{advance({0,0},0,-1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{smoothstep(1.1);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"dynamics invariants OK\n";
}
