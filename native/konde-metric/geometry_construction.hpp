#pragma once
#include <cmath>
#include <optional>
#include <stdexcept>
namespace kongo_math {
struct Point { double x,y; };
inline Point operator+(Point a,Point b){return {a.x+b.x,a.y+b.y};}
inline Point operator-(Point a,Point b){return {a.x-b.x,a.y-b.y};}
inline Point operator*(Point a,double s){return {a.x*s,a.y*s};}
inline double dot(Point a,Point b){return a.x*b.x+a.y*b.y;}
inline double cross(Point a,Point b){return a.x*b.y-a.y*b.x;}
inline double norm(Point a){return std::hypot(a.x,a.y);}
inline double distance(Point a,Point b){return norm(a-b);}
inline Point interpolate(Point a,Point b,double t){return a+(b-a)*t;}
inline Point midpoint(Point a,Point b){return interpolate(a,b,0.5);}
inline Point unit(Point a){
  double n=norm(a);
  if(!(n>0)||!std::isfinite(n))throw std::domain_error("invalid direction");
  return {a.x/n,a.y/n};
}
inline Point project(Point p,Point a,Point b){
  auto u=unit(b-a);return a+u*dot(p-a,u);
}
inline Point reflect(Point p,Point a,Point b){return project(p,a,b)*2-p;}
inline double angle(Point a,Point b){
  a=unit(a);b=unit(b);return std::atan2(cross(a,b),dot(a,b));
}
// Infinite lines; parallel and coincident lines have no unique result.
// Tolerance is angular, not dependent on segment length.
inline std::optional<Point> intersect_lines(Point a,Point b,Point c,Point d){
  auto u=unit(b-a),v=unit(d-c);
  double det=cross(u,v);
  if(std::abs(det)<=1e-12)return std::nullopt;
  return a+u*(cross(c-a,v)/det);
}
inline Point circle_point(Point center,double radius,double radians){
  if(!(radius>=0)||!std::isfinite(radius)||!std::isfinite(radians))
    throw std::domain_error("invalid circle");
  return center+Point{std::cos(radians),std::sin(radians)}*radius;
}
inline Point rotate(Point p,Point center,double radians){
  auto q=p-center;double c=std::cos(radians),s=std::sin(radians);
  return center+Point{q.x*c-q.y*s,q.x*s+q.y*c};
}
} // namespace kongo_math
