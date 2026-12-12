#include "geometry_construction.hpp"
#include <iostream>
using namespace kongo_math;
static void check(bool ok){if(!ok)throw std::runtime_error("construction invariant failed");}
static bool near(double a,double b){return std::abs(a-b)<1e-9;}
static bool near(Point a,Point b){return near(a.x,b.x)&&near(a.y,b.y);}
int main(){
 const Point a{0,0},b{4,0},p{2,3};
 const double pi=std::acos(-1.0);
 check(near(midpoint(a,b),{2,0}));
 check(near(midpoint(a,midpoint(a,b)),{1,0}));
 check(near(distance(a,p),std::sqrt(13.0)));
 check(near(project(p,a,b),{2,0}));
 check(near(dot(p-project(p,a,b),b-a),0));
 check(near(reflect(reflect(p,a,b),a,b),p));
 check(near(angle({1,0},{0,1}),pi/2));
 auto hit=intersect_lines(a,b,{2,-1},{2,1});
 check(hit&&near(*hit,{2,0}));
 check(!intersect_lines(a,b,{0,1},{4,1}));
 check(!intersect_lines(a,b,{1,0},{2,0}));
 check(near(circle_point(p,3,pi/2),{2,6}));
 check(near(rotate(rotate(p,a,pi/3),a,-pi/3),p));
 check(near(distance(rotate(p,a,pi/3),a),distance(p,a)));
 bool rejected=false;try{project(p,a,a);}catch(const std::domain_error&){rejected=true;}
 check(rejected);
 rejected=false;try{circle_point(a,-1,0);}catch(const std::domain_error&){rejected=true;}
 check(rejected);
 std::cout<<"geometry construction invariants OK\n";
}
