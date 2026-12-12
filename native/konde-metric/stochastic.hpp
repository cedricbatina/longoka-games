#pragma once
#include "vector2.hpp"
#include <cstdint>
#include <cmath>
#include <limits>
#include <stdexcept>
#include <vector>

namespace kongo_math {

class SplitMix64 {
 public:
  explicit SplitMix64(std::uint64_t seed) : state_(seed) {}

  std::uint64_t next_u64() {
    std::uint64_t z=(state_+=0x9E3779B97F4A7C15ULL);
    z=(z^(z>>30))*0xBF58476D1CE4E5B9ULL;
    z=(z^(z>>27))*0x94D049BB133111EBULL;
    return z^(z>>31);
  }

  double unit_interval() {
    // Exact 53-bit mapping to [0,1), independent of std::uniform_real_distribution.
    return static_cast<double>(next_u64()>>11) * (1.0/9007199254740992.0);
  }

  bool bernoulli(double probability) {
    if(!std::isfinite(probability)||probability<0||probability>1)
      throw std::domain_error("invalid probability");
    if(probability==0)return false;
    if(probability==1)return true;
    return unit_interval()<probability;
  }

  std::uint64_t bounded(std::uint64_t bound) {
    if(bound==0)throw std::domain_error("invalid bound");
    // Rejection removes modulo bias.
    const std::uint64_t threshold = (0ULL-bound)%bound;
    for(;;){
      const std::uint64_t r=next_u64();
      if(r>=threshold)return r%bound;
    }
  }

 private:
  std::uint64_t state_;
};

inline std::size_t categorical(
    SplitMix64& rng,const std::vector<double>& weights) {
  if(weights.empty())throw std::domain_error("empty distribution");
  double total=0;
  for(double w:weights){
    if(!std::isfinite(w)||w<0)throw std::domain_error("invalid weight");
    total+=w;
  }
  if(!(total>0)||!std::isfinite(total))throw std::domain_error("invalid distribution");
  const double target=rng.unit_interval()*total;
  double cumulative=0;
  for(std::size_t i=0;i<weights.size();++i){
    cumulative+=weights[i];
    if(target<cumulative)return i;
  }
  return weights.size()-1;
}

inline Vec2 lattice_walk_step(SplitMix64& rng,Vec2 position,double step=1) {
  if(!std::isfinite(step)||step<0)throw std::domain_error("invalid walk step");
  switch(rng.bounded(4)){
    case 0:return position+Vec2{ step,0};
    case 1:return position+Vec2{-step,0};
    case 2:return position+Vec2{0, step};
    default:return position+Vec2{0,-step};
  }
}

inline std::vector<Vec2> lattice_walk(
    std::uint64_t seed,std::size_t steps,Vec2 start={0,0},double step=1) {
  if(steps>1000000)throw std::domain_error("walk too long");
  SplitMix64 rng(seed);
  std::vector<Vec2> path;
  path.reserve(steps+1);
  path.push_back(start);
  for(std::size_t i=0;i<steps;++i)path.push_back(lattice_walk_step(rng,path.back(),step));
  return path;
}

inline std::size_t transition(
    SplitMix64& rng,std::size_t state,
    const std::vector<std::vector<double>>& matrix) {
  if(state>=matrix.size())throw std::domain_error("invalid state");
  for(const auto& row:matrix)
    if(row.size()!=matrix.size())throw std::domain_error("non-square transition matrix");
  return categorical(rng,matrix[state]);
}

} // namespace kongo_math
