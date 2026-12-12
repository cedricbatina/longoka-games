#include "stochastic.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static void check(bool ok){if(!ok)throw std::runtime_error("stochastic invariant failed");}
static bool near(double a,double b,double e=1e-12){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-12){return near(a.x,b.x,e)&&near(a.y,b.y,e);}

int main(){
  SplitMix64 a(42),b(42),c(43);
  for(int i=0;i<32;++i)check(a.next_u64()==b.next_u64());
  check(c.next_u64()!=SplitMix64(42).next_u64());

  SplitMix64 u(7);
  for(int i=0;i<1000;++i){
    const double x=u.unit_interval();
    check(x>=0&&x<1);
  }

  SplitMix64 edge(1);
  check(!edge.bernoulli(0));
  check(edge.bernoulli(1));

  SplitMix64 boundedRng(99);
  for(int i=0;i<1000;++i)check(boundedRng.bounded(7)<7);

  SplitMix64 cat1(1234),cat2(1234);
  const std::vector<double> weights={0,1,3,6};
  for(int i=0;i<64;++i)check(categorical(cat1,weights)==categorical(cat2,weights));

  const auto p1=lattice_walk(20261212,100,{3,-2},0.5);
  const auto p2=lattice_walk(20261212,100,{3,-2},0.5);
  check(p1.size()==101&&p2.size()==101);
  for(std::size_t i=0;i<p1.size();++i)check(near(p1[i],p2[i]));
  for(std::size_t i=1;i<p1.size();++i)check(near(distance(p1[i],p1[i-1]),0.5));

  SplitMix64 markov1(777),markov2(777);
  const std::vector<std::vector<double>> matrix={{1,0,0},{0.2,0.3,0.5},{0,0,1}};
  std::size_t s1=1,s2=1;
  for(int i=0;i<50;++i){s1=transition(markov1,s1,matrix);s2=transition(markov2,s2,matrix);check(s1==s2);}
  check(transition(markov1,0,matrix)==0);
  check(transition(markov1,2,matrix)==2);

  bool rejected=false;
  try{SplitMix64 r(1);r.bounded(0);}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{SplitMix64 r(1);categorical(r,{0,0});}catch(const std::domain_error&){rejected=true;}
  check(rejected);
  rejected=false;
  try{lattice_walk(1,1000001);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"stochastic invariants OK\n";
}
