#include "signal.hpp"
#include <iostream>
using namespace kongo_math;
void check(bool b){if(!b)throw std::runtime_error("signal invariant");}
bool near(double a,double b){return std::abs(a-b)<1e-10;}
int main(){
 const double pi=std::acos(-1.0);
 Wave a{2,.125,0,0},b{2,.125,pi,0},c{2,.125,0,1};
 for(int t=0;t<32;++t){
  check(near(a.at(t),a.at(t+8)));
  check(near(superpose({a,b},t),0));
  check(near(superpose({a,a},t),2*a.at(t)));
  check(near(c.at(t),a.at(t-1)));
 }
 auto s=sample({a},0,.5,17);
 check(s.size()==17&&near(s.front(),s.back())&&near(s[4],2));
 bool rejected=false;try{sample({a},0,0,1);}catch(const std::domain_error&){rejected=true;}check(rejected);
 rejected=false;try{Wave{1,-1,0,0}.at(0);}catch(const std::domain_error&){rejected=true;}check(rejected);
 std::cout<<"signal invariants OK\n";
}
