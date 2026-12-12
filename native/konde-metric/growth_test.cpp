#include "growth.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a, double b, double e = 1e-10) { return std::abs(a - b) <= e; }
static bool near(Point a, Point b, double e = 1e-10) {
  return near(a.x, b.x, e) && near(a.y, b.y, e);
}
static void check(bool ok) {
  if (!ok) throw std::runtime_error("growth invariant failed");
}

int main() {
  const Branch trunk{{0, 0}, {0, 2}};
  check(near(branch_length(trunk), 2));
  check(near(branch_point(trunk, 0), trunk.start));
  check(near(branch_point(trunk, 1), trunk.end));
  check(near(branch_point(trunk, 0.5), midpoint(trunk.start, trunk.end)));

  const Branch other{{2, 0}, {2, 2}};
  check(near(interpolate_branches(trunk, other, 0).start, trunk.start));
  check(near(interpolate_branches(trunk, other, 1).end, other.end));
  check(near(interpolate_branches(trunk, other, 0.5).start, {1, 0}));

  const auto halves = subdivide(trunk, 2);
  check(halves.size() == 2);
  check(near(halves[0].end, {0, 1}));
  check(near(halves[1].start, {0, 1}));
  check(near(branch_length(halves[0]), 1));

  const double right_angle = std::acos(-1.0) / 2.0;
  const Bifurcation split = bifurcate(trunk, right_angle, 0.5);
  check(near(split.left.start, trunk.end));
  check(near(split.right.start, trunk.end));
  check(near(split.left.end, {-1, 2}));
  check(near(split.right.end, {1, 2}));
  check(near(branch_length(split.left), 1));

  const auto tree = grow(trunk, right_angle, 0.5, 2);
  check(tree.size() == 7);
  check(near(tree[0].end, trunk.end));
  check(near(tree[1].start, trunk.end));
  check(near(tree[2].start, trunk.end));

  check(near(aggregate({{0, 0}, {3, 0}, {0, 3}}), {1, 1}));
  check(near(aggregate_endpoints({trunk}), trunk.end));

  bool rejected = false;
  try { branch_point(trunk, 1.1); } catch (const std::domain_error&) { rejected = true; }
  check(rejected);
  rejected = false;
  try { grow(trunk, right_angle, 0.5, 13); } catch (const std::domain_error&) { rejected = true; }
  check(rejected);
  rejected = false;
  try { aggregate({}); } catch (const std::domain_error&) { rejected = true; }
  check(rejected);
  rejected = false;
  try { bifurcate(trunk, 0, 0); } catch (const std::domain_error&) { rejected = true; }
  check(rejected);

  std::cout << "growth invariants OK\n";
}
