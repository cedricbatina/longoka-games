#pragma once
#include <cmath>
#include <stdexcept>

namespace kongo_math {

struct Vec2 {
  double x;
  double y;
};

inline Vec2 operator+(Vec2 a, Vec2 b) { return {a.x+b.x, a.y+b.y}; }
inline Vec2 operator-(Vec2 a, Vec2 b) { return {a.x-b.x, a.y-b.y}; }
inline Vec2 operator*(Vec2 a, double s) { return {a.x*s, a.y*s}; }
inline Vec2 operator*(double s, Vec2 a) { return a*s; }
inline Vec2 operator/(Vec2 a, double s) {
  if (!std::isfinite(s) || s == 0) throw std::domain_error("invalid divisor");
  return {a.x/s, a.y/s};
}
inline double dot(Vec2 a, Vec2 b) { return a.x*b.x+a.y*b.y; }
inline double cross(Vec2 a, Vec2 b) { return a.x*b.y-a.y*b.x; }
inline double norm(Vec2 a) { return std::hypot(a.x,a.y); }
inline double distance(Vec2 a, Vec2 b) { return norm(a-b); }
inline Vec2 unit(Vec2 a) {
  const double n=norm(a);
  if (!(n>0) || !std::isfinite(n)) throw std::domain_error("invalid direction");
  return a/n;
}

} // namespace kongo_math
