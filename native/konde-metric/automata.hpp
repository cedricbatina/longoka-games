#pragma once
#include "transport.hpp"
#include <cmath>
#include <stdexcept>

namespace kongo_math {

enum class Neighborhood { VonNeumann, Moore };

inline bool occupied(double value) {
  if (!std::isfinite(value)) throw std::domain_error("non-finite cell");
  return value >= 1.0;
}

inline int neighborhood_limit(Neighborhood neighborhood) {
  return neighborhood == Neighborhood::Moore ? 8 : 4;
}

inline int count_occupied_neighbors(
    const ScalarGrid2D& grid, std::size_t x, std::size_t y,
    Neighborhood neighborhood, Boundary2D boundary = Boundary2D::Clamp) {
  const int offsets[8][2] = {
    {1, 0}, {-1, 0}, {0, 1}, {0, -1},
    {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
  };
  const int count_limit = neighborhood_limit(neighborhood);
  int count = 0;
  const long ix = static_cast<long>(x);
  const long iy = static_cast<long>(y);
  for (int i = 0; i < count_limit; ++i) {
    if (occupied(sample_cell(grid, ix + offsets[i][0], iy + offsets[i][1], boundary)))
      ++count;
  }
  return count;
}

inline double apply_local_rule(double current, int neighbors, int birth, int survival) {
  if (birth < 0 || birth > 8 || survival < 0 || survival > 8)
    throw std::domain_error("invalid local rule");
  if (!std::isfinite(current)) throw std::domain_error("non-finite cell");
  if (neighbors < 0) throw std::domain_error("invalid neighborhood");
  if (occupied(current)) return neighbors >= survival ? 1.0 : 0.0;
  return neighbors >= birth ? 1.0 : 0.0;
}

inline void require_automata_grid(const ScalarGrid2D& grid) {
  if (grid.width == 0 || grid.height == 0 || grid.width > 256 || grid.height > 256)
    throw std::domain_error("invalid automata grid");
}

inline ScalarGrid2D next_generation(
    const ScalarGrid2D& grid, Neighborhood neighborhood, int birth, int survival,
    Boundary2D boundary = Boundary2D::Clamp) {
  require_automata_grid(grid);
  if (birth < 0 || birth > 8 || survival < 0 || survival > 8)
    throw std::domain_error("invalid local rule");
  ScalarGrid2D out(grid.width, grid.height);
  for (std::size_t y = 0; y < grid.height; ++y) {
    for (std::size_t x = 0; x < grid.width; ++x) {
      const int neighbors = count_occupied_neighbors(grid, x, y, neighborhood, boundary);
      out.at(x, y) = apply_local_rule(grid.at(x, y), neighbors, birth, survival);
    }
  }
  return out;
}

// Active cells stay. An empty cell activates when its occupied neighborhood
// reaches the threshold. Steps are capped at 4096.
inline ScalarGrid2D propagate(
    const ScalarGrid2D& grid, Neighborhood neighborhood, int steps, int threshold,
    Boundary2D boundary = Boundary2D::Clamp) {
  if (steps < 0 || steps > 4096 || threshold < 0 || threshold > 8)
    throw std::domain_error("invalid propagation");
  ScalarGrid2D current = grid;
  for (int step = 0; step < steps; ++step)
    current = next_generation(current, neighborhood, threshold, 0, boundary);
  return current;
}

} // namespace kongo_math
