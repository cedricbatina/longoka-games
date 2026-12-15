#include "image_analysis.hpp"
#include <cmath>
#include <iostream>
#include <stdexcept>
using namespace kongo_math;

static bool near(double a,double b,double e=1e-10){return std::abs(a-b)<=e;}
static bool near(Vec2 a,Vec2 b,double e=1e-10){return near(a.x,b.x,e)&&near(a.y,b.y,e);}
static void check(bool ok){if(!ok)throw std::runtime_error("image analysis invariant failed");}

int main(){
  ScalarGrid2D flat(5,5,0.5);
  const auto fm=analyze_image(flat);
  check(near(fm.mean,0.5));
  check(near(fm.contrast_stddev,0));
  check(near(fm.sharpness,0));
  check(near(fm.edge_density,0));
  check(near(fm.intensity_centroid,{2,2}));

  ScalarGrid2D edge(5,5,0);
  for(std::size_t y=0;y<5;++y)for(std::size_t x=3;x<5;++x)edge.at(x,y)=1;
  const auto em=analyze_image(edge,0.5);
  check(em.contrast_stddev>0);
  check(em.sharpness>0);
  check(em.edge_density>0);
  check(em.intensity_centroid.x>2);

  ScalarGrid2D point(5,5,0);
  point.at(4,2)=1;
  check(near(centroid_offset_from_center(point),{2,0}));

  ScalarGrid2D shifted=edge;
  shifted.at(0,0)=1;
  check(frame_difference(edge,edge)==0);
  check(frame_difference(edge,shifted)>0);

  bool rejected=false;
  try{frame_difference(ScalarGrid2D(2,2),ScalarGrid2D(3,2));}
  catch(const std::domain_error&){rejected=true;}
  check(rejected);

  ScalarGrid2D white(5,5,1);
  auto empty=analyze_visual_mass(white,1);
  check(!empty.has_mass && near(empty.occupied_fraction,0));
  white.at(0,2)=0;
  auto dark=analyze_visual_mass(white,1);
  check(dark.has_mass && near(dark.centroid,{0.1,0.5}));
  check(near(dark.left_fraction,1) && near(dark.top_fraction,0.5));
  check(near(dark.occupied_fraction,0.04));
  ScalarGrid2D black(5,5,0);
  black.at(0,2)=1;
  auto light=analyze_visual_mass(black,0);
  check(near(light.centroid,dark.centroid));
  white.at(4,2)=0;
  auto balanced=analyze_visual_mass(white,1);
  check(near(balanced.centroid,{0.5,0.5}) && near(balanced.left_fraction,0.5));
  rejected=false;
  try{analyze_visual_mass(white,1,0);}catch(const std::domain_error&){rejected=true;}
  check(rejected);

  std::cout<<"image analysis invariants OK\n";
}
