#include "automata.hpp"
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static void check(bool ok) {
  if (!ok) throw std::runtime_error("automata invariant failed");
}

static int occupied_count(const ScalarGrid2D& grid) {
  int count = 0;
  for (double value : grid.values)
    if (occupied(value)) ++count;
  return count;
}

int main() {
  ScalarGrid2D seed(3, 3);
  seed.at(1, 1) = 1;
  check(count_occupied_neighbors(seed, 1, 1, Neighborhood::VonNeumann, Boundary2D::FixedZero) == 0);
  check(count_occupied_neighbors(seed, 1, 0, Neighborhood::VonNeumann, Boundary2D::FixedZero) == 1);
  check(count_occupied_neighbors(seed, 0, 0, Neighborhood::Moore, Boundary2D::FixedZero) == 1);
  check(count_occupied_neighbors(seed, 2, 2, Neighborhood::VonNeumann, Boundary2D::FixedZero) == 0);

  check(apply_local_rule(0, 1, 1, 0) == 1);
  check(apply_local_rule(0, 1, 2, 0) == 0);
  check(apply_local_rule(1, 0, 1, 0) == 1);
  check(apply_local_rule(1, 0, 1, 1) == 0);

  const auto born = next_generation(seed, Neighborhood::VonNeumann, 1, 0, Boundary2D::FixedZero);
  check(occupied_count(born) == 5);
  check(occupied(born.at(1, 1)));
  check(occupied(born.at(1, 0)));
  check(!occupied(born.at(0, 0)));

  const auto held = next_generation(seed, Neighborhood::VonNeumann, 2, 0, Boundary2D::FixedZero);
  check(occupied_count(held) == 1);

  ScalarGrid2D corner(5, 5);
  corner.at(0, 0) = 1;
  const auto wave = propagate(corner, Neighborhood::VonNeumann, 2, 1, Boundary2D::FixedZero);
  check(occupied(wave.at(0, 0)));
  check(occupied(wave.at(1, 0)));
  check(occupied(wave.at(0, 1)));
  check(occupied(wave.at(2, 0)));
  check(occupied(wave.at(0, 2)));
  check(occupied(wave.at(1, 1)));
  check(!occupied(wave.at(3, 0)));
  check(occupied_count(wave) == 6);

  const auto still = propagate(corner, Neighborhood::VonNeumann, 0, 1, Boundary2D::FixedZero);
  check(occupied_count(still) == 1);

  bool rejected = false;
  try { apply_local_rule(0, 1, -1, 0); } catch (const std::domain_error&) { rejected = true; }
  check(rejected);
  rejected = false;
  try { propagate(corner, Neighborhood::Moore, -1, 1); } catch (const std::domain_error&) { rejected = true; }
  check(rejected);
  rejected = false;
  try {
    ScalarGrid2D wide(257, 1);
    next_generation(wide, Neighborhood::VonNeumann, 1, 0);
  } catch (const std::domain_error&) { rejected = true; }
  check(rejected);

  std::cout << "automata invariants OK\n";
}
