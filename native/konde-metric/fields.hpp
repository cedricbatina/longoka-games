#pragma once
#include <cmath>
#include <stdexcept>
namespace kongo_math {

struct Vec2 { double x,y; };
inline Vec2 operator+(Vec2 a,Vec2 b){return {a.x+b.x,a.y+b.y};}
inline Vec2 operator-(Vec2 a,Vec2 b){return {a.x-b.x,a.y-b.y};}
inline Vec2 operator*(Vec2 a,double s){return {a.x*s,a.y*s};}
inline double dot(Vec2 a,Vec2 b){return a.x*b.x+a.y*b.y;}
inline double norm(Vec2 a){return std::hypot(a.x,a.y);}

struct Body2D {
  Vec2 position;
  Vec2 velocity;
};

inline Vec2 spring_acceleration(Vec2 displacement,double stiffness,double mass){
  if(!std::isfinite(stiffness)||stiffness<0||!std::isfinite(mass)||mass<=0)
    throw std::domain_error("invalid spring");
  return displacement*(-stiffness/mass);
}

inline Vec2 inverse_square_acceleration(Vec2 from,Vec2 source,double strength,double softening=0){
  if(!std::isfinite(strength)||!std::isfinite(softening)||softening<0)
    throw std::domain_error("invalid field");
  const Vec2 d=source-from;
  const double r2=dot(d,d)+softening*softening;
  if(!(r2>0)||!std::isfinite(r2))throw std::domain_error("singular field");
  const double r=std::sqrt(r2);
  return d*(strength/(r2*r));
}

inline Body2D step_constant_acceleration(Body2D s,Vec2 acceleration,double dt){
  if(!std::isfinite(dt)||dt<0||!std::isfinite(acceleration.x)||!std::isfinite(acceleration.y))
    throw std::domain_error("invalid trajectory step");
  s.position=s.position+s.velocity*dt+acceleration*(0.5*dt*dt);
  s.velocity=s.velocity+acceleration*dt;
  return s;
}

inline Body2D velocity_verlet(Body2D s,Vec2 a0,Vec2 a1,double dt){
  if(!std::isfinite(dt)||dt<0)throw std::domain_error("invalid verlet dt");
  if(!std::isfinite(a0.x)||!std::isfinite(a0.y)||!std::isfinite(a1.x)||!std::isfinite(a1.y))
    throw std::domain_error("invalid verlet acceleration");
  s.position=s.position+s.velocity*dt+a0*(0.5*dt*dt);
  s.velocity=s.velocity+(a0+a1)*(0.5*dt);
  return s;
}

inline double oscillator_energy(Vec2 displacement,Vec2 velocity,double stiffness,double mass){
  if(!std::isfinite(stiffness)||stiffness<0||!std::isfinite(mass)||mass<=0)
    throw std::domain_error("invalid oscillator");
  return 0.5*stiffness*dot(displacement,displacement)+0.5*mass*dot(velocity,velocity);
}

} // namespace kongo_math
