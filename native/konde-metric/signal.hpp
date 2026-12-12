#pragma once
#include <cmath>
#include <stdexcept>
#include <vector>
namespace kongo_math {
// Frequency in cycles per time unit; delay in time units; phase in radians.
struct Wave {
 double amplitude,frequency,phase,delay;
 double at(double t) const {
  if(!std::isfinite(t)||!std::isfinite(amplitude)||!std::isfinite(frequency)||
     frequency<0||!std::isfinite(phase)||!std::isfinite(delay))
    throw std::domain_error("invalid wave");
  const double arg=2*std::acos(-1.0)*frequency*(t-delay)+phase;
  if(!std::isfinite(arg))throw std::domain_error("wave phase overflow");
  return amplitude*std::sin(arg);
 }
};
inline double superpose(const std::vector<Wave>& waves,double t){
 double sum=0;for(const auto& w:waves)sum+=w.at(t);
 if(!std::isfinite(sum))throw std::domain_error("signal overflow");
 return sum;
}
inline std::vector<double> sample(const std::vector<Wave>& waves,double start,double dt,size_t count){
 if(!std::isfinite(start)||!std::isfinite(dt)||dt<=0||count>1000000)
   throw std::domain_error("invalid sampling grid");
 std::vector<double> out;out.reserve(count);
 for(size_t i=0;i<count;++i)out.push_back(superpose(waves,start+dt*i));
 return out;
}
} // namespace kongo_math
