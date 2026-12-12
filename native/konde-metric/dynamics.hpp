#pragma once
#include <cmath>
#include <stdexcept>
namespace kongo_math {

struct Motion1D {
  double position;
  double velocity;
};

inline void require_finite(double v, const char* message) {
  if (!std::isfinite(v)) throw std::domain_error(message);
}

inline Motion1D advance(Motion1D s, double acceleration, double dt) {
  require_finite(s.position, "invalid position");
  require_finite(s.velocity, "invalid velocity");
  require_finite(acceleration, "invalid acceleration");
  if (!std::isfinite(dt) || dt < 0) throw std::domain_error("invalid dt");
  return {
    s.position + s.velocity * dt + 0.5 * acceleration * dt * dt,
    s.velocity + acceleration * dt
  };
}

inline Motion1D apply_impulse(Motion1D s, double impulse, double mass) {
  require_finite(impulse, "invalid impulse");
  if (!std::isfinite(mass) || mass <= 0) throw std::domain_error("invalid mass");
  s.velocity += impulse / mass;
  if (!std::isfinite(s.velocity)) throw std::domain_error("velocity overflow");
  return s;
}

inline Motion1D damp_velocity(Motion1D s, double rate, double dt) {
  if (!std::isfinite(rate) || rate < 0 || !std::isfinite(dt) || dt < 0)
    throw std::domain_error("invalid damping");
  s.velocity *= std::exp(-rate * dt);
  return s;
}

inline double momentum(double mass, double velocity) {
  if (!std::isfinite(mass) || mass <= 0 || !std::isfinite(velocity))
    throw std::domain_error("invalid momentum input");
  return mass * velocity;
}

inline double kinetic_energy(double mass, double velocity) {
  if (!std::isfinite(mass) || mass <= 0 || !std::isfinite(velocity))
    throw std::domain_error("invalid kinetic input");
  return 0.5 * mass * velocity * velocity;
}

inline double lerp(double a, double b, double t) {
  if (!std::isfinite(a) || !std::isfinite(b) || !std::isfinite(t) || t < 0 || t > 1)
    throw std::domain_error("invalid interpolation");
  return a + (b - a) * t;
}

inline double smoothstep(double t) {
  if (!std::isfinite(t) || t < 0 || t > 1)
    throw std::domain_error("invalid normalized time");
  return t * t * (3.0 - 2.0 * t);
}

struct Collision1D {
  double v1;
  double v2;
};

inline Collision1D elastic_collision(
    double m1, double v1, double m2, double v2) {
  if (!std::isfinite(m1) || !std::isfinite(m2) || m1 <= 0 || m2 <= 0 ||
      !std::isfinite(v1) || !std::isfinite(v2))
    throw std::domain_error("invalid collision input");
  const double total = m1 + m2;
  return {
    ((m1 - m2) * v1 + 2.0 * m2 * v2) / total,
    (2.0 * m1 * v1 + (m2 - m1) * v2) / total
  };
}

} // namespace kongo_math
