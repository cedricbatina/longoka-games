#pragma once
#include "geometry_construction.hpp"
#include <algorithm>
#include <cmath>
#include <optional>
#include <stdexcept>

namespace kongo_math {

struct Ray2D {
  Point origin;
  Point direction;
};

inline Ray2D make_ray(Point origin, Point direction) {
  return {origin, unit(direction)};
}

inline Point ray_point(const Ray2D& ray, double t) {
  if (!std::isfinite(t) || t < 0) throw std::domain_error("invalid ray parameter");
  return ray.origin + unit(ray.direction) * t;
}

inline Point reflect_direction(Point incident, Point normal) {
  const Point i = unit(incident);
  Point n = unit(normal);
  if (dot(i,n) > 0) n = n * -1.0;
  return unit(i - n * (2.0 * dot(i,n)));
}

// Snell refraction. Returns no direction for total internal reflection.
inline std::optional<Point> refract_direction(
    Point incident, Point normal, double n_from, double n_to) {
  if (!std::isfinite(n_from) || !std::isfinite(n_to) || n_from <= 0 || n_to <= 0)
    throw std::domain_error("invalid refractive index");
  const Point i = unit(incident);
  Point n = unit(normal);
  double cos_i = -dot(i,n);
  if (cos_i < 0) {
    n = n * -1.0;
    cos_i = -dot(i,n);
  }
  cos_i = std::clamp(cos_i, 0.0, 1.0);
  const double eta = n_from / n_to;
  const double k = 1.0 - eta * eta * (1.0 - cos_i * cos_i);
  if (k < 0) return std::nullopt;
  return unit(i * eta + n * (eta * cos_i - std::sqrt(k)));
}

inline double schlick_reflectance(double cos_incident, double n_from, double n_to) {
  if (!std::isfinite(cos_incident) || cos_incident < 0 || cos_incident > 1 ||
      !std::isfinite(n_from) || !std::isfinite(n_to) || n_from <= 0 || n_to <= 0)
    throw std::domain_error("invalid reflectance input");
  const double r = (n_from - n_to) / (n_from + n_to);
  const double r0 = r * r;
  const double m = 1.0 - cos_incident;
  return r0 + (1.0 - r0) * m * m * m * m * m;
}

inline double beer_lambert(double intensity, double absorption, double distance) {
  if (!std::isfinite(intensity) || intensity < 0 ||
      !std::isfinite(absorption) || absorption < 0 ||
      !std::isfinite(distance) || distance < 0)
    throw std::domain_error("invalid attenuation input");
  return intensity * std::exp(-absorption * distance);
}

} // namespace kongo_math
