#pragma once
#include "geometry_construction.hpp"
#include <cmath>
#include <stdexcept>
#include <vector>

namespace kongo_math {

struct Branch {
  Point start;
  Point end;
};

struct Bifurcation {
  Branch left;
  Branch right;
};

inline void require_point(Point p) {
  if (!std::isfinite(p.x) || !std::isfinite(p.y))
    throw std::domain_error("invalid point");
}

inline double branch_length(Branch branch) {
  require_point(branch.start);
  require_point(branch.end);
  return distance(branch.start, branch.end);
}

inline Point branch_point(Branch branch, double t) {
  if (!std::isfinite(t) || t < 0 || t > 1)
    throw std::domain_error("invalid branch parameter");
  require_point(branch.start);
  require_point(branch.end);
  return interpolate(branch.start, branch.end, t);
}

inline Branch interpolate_branches(Branch a, Branch b, double t) {
  if (!std::isfinite(t) || t < 0 || t > 1)
    throw std::domain_error("invalid branch parameter");
  branch_point(a, 0);
  branch_point(b, 0);
  return {interpolate(a.start, b.start, t), interpolate(a.end, b.end, t)};
}

inline std::vector<Branch> subdivide(Branch branch, int parts) {
  if (parts < 1 || parts > 256) throw std::domain_error("invalid subdivision");
  if (!(branch_length(branch) > 0)) throw std::domain_error("invalid branch");
  std::vector<Branch> parts_out;
  parts_out.reserve(static_cast<std::size_t>(parts));
  for (int i = 0; i < parts; ++i) {
    const double t0 = static_cast<double>(i) / parts;
    const double t1 = static_cast<double>(i + 1) / parts;
    parts_out.push_back({branch_point(branch, t0), branch_point(branch, t1)});
  }
  return parts_out;
}

inline Bifurcation bifurcate(Branch parent, double angle, double scale) {
  if (!std::isfinite(angle) || !std::isfinite(scale) || !(scale > 0))
    throw std::domain_error("invalid bifurcation");
  const Point direction = parent.end - parent.start;
  if (!(norm(direction) > 0) || !std::isfinite(norm(direction)))
    throw std::domain_error("invalid branch");
  const Point origin{0, 0};
  const Branch left{parent.end, parent.end + rotate(direction, origin, angle) * scale};
  const Branch right{parent.end, parent.end + rotate(direction, origin, -angle) * scale};
  if (!std::isfinite(left.end.x) || !std::isfinite(left.end.y) ||
      !std::isfinite(right.end.x) || !std::isfinite(right.end.y))
    throw std::domain_error("invalid bifurcation");
  return {left, right};
}

// Depth 0 keeps the trunk. Each further level bifurcates every tip.
// Depth is capped at 12 (8191 branches).
inline std::vector<Branch> grow(Branch trunk, double angle, double scale, int depth) {
  if (depth < 0 || depth > 12) throw std::domain_error("invalid growth depth");
  bifurcate(trunk, angle, scale);
  std::vector<Branch> level{trunk};
  std::vector<Branch> all{trunk};
  for (int generation = 0; generation < depth; ++generation) {
    std::vector<Branch> next;
    next.reserve(level.size() * 2);
    for (const Branch& branch : level) {
      const Bifurcation split = bifurcate(branch, angle, scale);
      next.push_back(split.left);
      next.push_back(split.right);
    }
    all.insert(all.end(), next.begin(), next.end());
    level.swap(next);
  }
  return all;
}

inline Point aggregate(const std::vector<Point>& points) {
  if (points.empty() || points.size() > 100000)
    throw std::domain_error("invalid aggregate");
  Point sum{0, 0};
  for (Point point : points) {
    require_point(point);
    sum = sum + point;
  }
  return sum / static_cast<double>(points.size());
}

inline Point aggregate_endpoints(const std::vector<Branch>& branches) {
  std::vector<Point> tips;
  tips.reserve(branches.size());
  for (const Branch& branch : branches) tips.push_back(branch.end);
  return aggregate(tips);
}

} // namespace kongo_math
