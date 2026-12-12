#include <array>
#include "signal.hpp"
#include <map>
#include <utility>
#include <fstream>
#include <cmath>
#include <functional>
#include <stdexcept>
#include <iostream>
#include <sstream>
#include <string>
#include <thread>
#include <vector>

// Primitives formelles sur un carré synthétique.
// Ce ne sont pas les glyphes publiés, ni une preuve cosmogonique.
// Les noms POL, MIR, ROT, SCALE, INV, PROJ, MOV, EQ reprennent
// la table neutre déjà écrite. Le facteur 2 est un paramètre entier.

struct Pt {
  long x;
  long y;
};

using Fig = std::vector<Pt>;

static bool same(const Fig& a, const Fig& b) {
  if (a.size() != b.size()) return false;
  for (size_t i = 0; i < a.size(); i++) {
    if (a[i].x != b[i].x || a[i].y != b[i].y) return false;
  }
  return true;
}

static Fig polMinus(const Fig& fig) {
  Fig out;
  out.reserve(fig.size());
  for (const Pt& p : fig) out.push_back({-p.x, -p.y});
  return out;
}

static Fig mirrorVertical(const Fig& fig, long cx) {
  Fig out;
  out.reserve(fig.size());
  for (const Pt& p : fig) out.push_back({2 * cx - p.x, p.y});
  return out;
}

static Fig rotate90(const Fig& fig, long cx, long cy) {
  Fig out;
  out.reserve(fig.size());
  for (const Pt& p : fig) {
    const long dx = p.x - cx;
    const long dy = p.y - cy;
    out.push_back({cx - dy, cy + dx});
  }
  return out;
}

static Fig scaleFrom(const Fig& fig, long cx, long cy, long factor) {
  Fig out;
  out.reserve(fig.size());
  for (const Pt& p : fig) {
    out.push_back({cx + factor * (p.x - cx), cy + factor * (p.y - cy)});
  }
  return out;
}

static Fig moveBy(const Fig& fig, long dx, long dy) {
  Fig out;
  out.reserve(fig.size());
  for (const Pt& p : fig) out.push_back({p.x + dx, p.y + dy});
  return out;
}

static Fig reverseOrder(const Fig& fig) {
  Fig out;
  out.reserve(fig.size());
  for (auto it = fig.rbegin(); it != fig.rend(); ++it) out.push_back(*it);
  return out;
}

static Fig projectHorizontal(const Fig& fig, long cy) {
  Fig out;
  out.reserve(fig.size());
  for (const Pt& p : fig) out.push_back({p.x, cy});
  return out;
}

using Transform = std::function<Fig(const Fig&)>;
static Fig compose(Fig state, const std::vector<Transform>& operations) {
  for (const auto& operation : operations) state = operation(state);
  return state;
}
static Fig contractHalf(Fig state, long cx, long cy) {
  for (Pt& p : state) {
    if ((p.x-cx)%2 || (p.y-cy)%2)
      throw std::domain_error("non-integral dyadic contraction");
    p.x=cx+(p.x-cx)/2; p.y=cy+(p.y-cy)/2;
  }
  return state;
}

static long centroidX(const Fig& fig) {
  long sum = 0;
  for (const Pt& p : fig) sum += p.x;
  return sum / static_cast<long>(fig.size());
}

static long centroidY(const Fig& fig) {
  long sum = 0;
  for (const Pt& p : fig) sum += p.y;
  return sum / static_cast<long>(fig.size());
}

static std::string points(const Fig& fig) {
  std::ostringstream out;
  for (size_t i = 0; i < fig.size(); i++) {
    if (i) out << ' ';
    out << fig[i].x << ',' << fig[i].y;
  }
  return out.str();
}


struct Edge { Pt a,b; };
static std::vector<Edge> kondeWindow(long x,long y,long w,long h) {
  if(w<1 || h<1 || w>256 || h>256 || x < -1000000 || x > 1000000 || y < -1000000 || y > 1000000)
    throw std::domain_error("window outside supported bounds");
  std::vector<Edge> edges;
  edges.reserve(static_cast<size_t>(3*w*h+w+h));
  for(long j=y;j<=y+h;++j)
    for(long i=x;i<x+w;++i) edges.push_back({{i,j},{i+1,j}});
  for(long i=x;i<=x+w;++i)
    for(long j=y;j<y+h;++j) edges.push_back({{i,j},{i,j+1}});
  for(long j=y;j<y+h;++j)
    for(long i=x;i<x+w;++i)
      if((i+j)%2==0) edges.push_back({{i,j},{i+1,j+1}});
      else edges.push_back({{i,j+1},{i+1,j}});
  return edges;
}
static bool exportKonde(const std::string& dir,long x,long y,long w,long h,const std::vector<Edge>& edges) {
  std::ofstream out(dir+"/konde-window.json");
  std::ofstream svg(dir+"/konde-window.svg");
  if(!out || !svg) return false;
  out << "{\"schema_version\":\"1.0\",\"external_id\":\"kongo-math:konde-window\","
      << "\"canon_write\":false,\"ai_calls\":0,\"coordinate_system\":\"x-right-y-down\","
      << "\"origin\":["<<x<<','<<y<<"],\"width\":"<<w<<",\"height\":"<<h
      << ",\"vertices\":"<<(w+1)*(h+1)<<",\"triangles\":"<<2*w*h<<",\"edges\":[";
  svg << "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\""<<x-0.1<<' '<<y-0.1<<' '<<w+0.2<<' '<<h+0.2<<"\">\n";
  bool first=true;
  for(const auto& e:edges) {
    if(!first) out<<',';
    first=false;
    out<<"[["<<e.a.x<<','<<e.a.y<<"],["<<e.b.x<<','<<e.b.y<<"]]";
    svg<<"<line x1=\""<<e.a.x<<"\" y1=\""<<e.a.y<<"\" x2=\""<<e.b.x<<"\" y2=\""<<e.b.y<<"\" stroke=\"black\" stroke-width=\"0.035\"/>\n";
  }
  out<<"]}\n"; svg<<"</svg>\n";
  out.close();svg.close();
  return out && svg && edges.size()==static_cast<size_t>(3*w*h+w+h);
}


static bool exportTopology(const std::string& dir,long x,long y,long w,long h,const std::vector<Edge>& edges) {
  const long vertices=(w+1)*(h+1), faces=2*w*h;
  const auto id=[=](long i,long j){return (j-y)*(w+1)+(i-x);};
  std::map<std::pair<long,long>,int> incidence;
  for(const auto& e:edges) {
    long a=id(e.a.x,e.a.y),b=id(e.b.x,e.b.y);
    if(a>b) std::swap(a,b);
    if(!incidence.emplace(std::make_pair(a,b),0).second) return false;
  }
  std::vector<std::array<long,3>> triangles;
  triangles.reserve(static_cast<size_t>(faces));
  for(long j=y;j<y+h;++j) for(long i=x;i<x+w;++i) {
    const long a=id(i,j),b=id(i+1,j),c=id(i+1,j+1),d=id(i,j+1);
    if((i+j)%2==0) {triangles.push_back({a,b,c});triangles.push_back({a,c,d});}
    else {triangles.push_back({a,b,d});triangles.push_back({b,c,d});}
  }
  for(const auto& t:triangles) for(int k=0;k<3;++k) {
    long a=t[k],b=t[(k+1)%3];if(a>b) std::swap(a,b);
    auto it=incidence.find({a,b});if(it==incidence.end()) return false;
    ++it->second;
  }
  long boundary=0;
  for(const auto& e:incidence) {
    if(e.second==1) ++boundary;
    else if(e.second!=2) return false;
  }
  if(boundary!=2*(w+h) || vertices-static_cast<long>(edges.size())+faces!=1 ||
     static_cast<long>(triangles.size())!=faces) return false;
  std::ofstream out(dir+"/konde-topology.json");
  if(!out) return false;
  out<<"{\"schema_version\":\"1.0\",\"external_id\":\"kongo-math:konde-topology\",\"canon_write\":false,\"ai_calls\":0,\"origin\":["<<x<<','<<y<<"],\"width\":"<<w<<",\"height\":"<<h<<",\"euler_characteristic\":1,\"boundary_edges\":"<<boundary<<",\"vertices\":[";
  for(long j=y;j<=y+h;++j) for(long i=x;i<=x+w;++i) {
    if(i!=x || j!=y) out<<',';
    out<<'['<<i<<','<<j<<']';
  }
  out<<"],\"triangles\":[";
  for(size_t i=0;i<triangles.size();++i) {
    if(i) out<<',';
    const auto& t=triangles[i];out<<'['<<t[0]<<','<<t[1]<<','<<t[2]<<']';
  }
  out<<"]}\n";out.close();return static_cast<bool>(out);
}


static bool exportExtrusion(const std::string& dir,long x,long y,long w,long h) {
  const long n=(w+1)*(h+1);
  const auto id=[=](long i,long j){return (j-y)*(w+1)+(i-x);};
  std::vector<std::array<long,3>> faces;
  faces.reserve(static_cast<size_t>(4*(w*h+w+h)));
  for(long j=y;j<y+h;++j) for(long i=x;i<x+w;++i) {
    const long a=id(i,j),b=id(i+1,j),c=id(i+1,j+1),d=id(i,j+1);
    const auto add=[&](long p,long q,long r){
      faces.push_back({r,q,p});faces.push_back({p+n,q+n,r+n});
    };
    if((i+j)%2==0){add(a,b,c);add(a,c,d);}
    else {add(a,b,d);add(b,c,d);}
  }
  const auto side=[&](long a,long b){
    faces.push_back({a,b,b+n});faces.push_back({a,b+n,a+n});
  };
  for(long i=x;i<x+w;++i){side(id(i,y),id(i+1,y));side(id(i+1,y+h),id(i,y+h));}
  for(long j=y;j<y+h;++j){side(id(x+w,j),id(x+w,j+1));side(id(x,j+1),id(x,j));}
  std::map<std::pair<long,long>,std::pair<int,int>> incidence;
  for(const auto& t:faces) for(int k=0;k<3;++k){
    long a=t[k],b=t[(k+1)%3];int sign=a<b?1:-1;
    if(a>b)std::swap(a,b);
    auto& e=incidence[{a,b}];++e.first;e.second+=sign;
  }
  for(const auto& e:incidence)if(e.second.first!=2||e.second.second!=0)return false;
  if(2*n-static_cast<long>(incidence.size())+static_cast<long>(faces.size())!=2)return false;
  // Local coordinates avoid cancellation from large translated origins.
  const auto point=[=](long v)->std::array<long long,3>{
    return {v%n%(w+1),v%n/(w+1),v/n};
  };
  long long volume6=0, area2=0, moment[3]={0,0,0};
  for(const auto& t:faces){
    const auto a=point(t[0]),b=point(t[1]),c=point(t[2]);
    const long long ux=b[0]-a[0],uy=b[1]-a[1],uz=b[2]-a[2];
    const long long vx=c[0]-a[0],vy=c[1]-a[1],vz=c[2]-a[2];
    const long long nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx;
    // All faces of this axis-aligned extrusion have axis-aligned normals.
    if((nx!=0)+(ny!=0)+(nz!=0)!=1)return false;
    area2+=(nx<0?-nx:nx)+(ny<0?-ny:ny)+(nz<0?-nz:nz);
    const long long d=a[0]*nx+a[1]*ny+a[2]*nz;
    volume6+=d;
    for(int k=0;k<3;++k)moment[k]+=d*(a[k]+b[k]+c[k]);
  }
  if(volume6!=6LL*w*h || area2!=4LL*(w*h+w+h))return false;
  if(moment[0]!=2LL*volume6*w || moment[1]!=2LL*volume6*h || moment[2]!=2LL*volume6)return false;
  std::ofstream metrics(dir+"/konde-metrics.json");
  if(!metrics)return false;
  metrics<<"{\"schema_version\":\"1.0\",\"canon_write\":false,\"ai_calls\":0,"
         <<"\"model\":\"formal-unit-extrusion\",\"volume\":"<<volume6/6
         <<",\"surface_area\":"<<area2/2<<",\"centroid_numerator\":["
         <<2LL*x+w<<','<<2LL*y+h<<",1],\"centroid_denominator\":2}\n";
  metrics.close();if(!metrics)return false;
  std::ofstream out(dir+"/konde-extrusion.obj");
  if(!out)return false;
  out<<"# Kongo-Math formal unit-height extrusion; not a historical glyph\n";
  for(long z=0;z<=1;++z)for(long j=y;j<=y+h;++j)for(long i=x;i<=x+w;++i)
    out<<"v "<<i<<' '<<j<<' '<<z<<'\n';
  for(const auto& t:faces)out<<"f "<<t[0]+1<<' '<<t[1]+1<<' '<<t[2]+1<<'\n';
  out.close();return static_cast<bool>(out);
}

// Three independent products, three filesets. Small windows stay on one thread.
// At 64 by 64 cells and above, at most three workers run. The fourth core stays free.
static bool exportProducts(const std::string& dir,long x,long y,long w,long h,const std::vector<Edge>& edges) {
  const auto geometry=[&]{return exportKonde(dir,x,y,w,h,edges);};
  const auto topology=[&]{return exportTopology(dir,x,y,w,h,edges);};
  const auto extrusion=[&]{return exportExtrusion(dir,x,y,w,h);};
#if !defined(KONDE_EXPORTS_SEQUENTIAL)
  if(static_cast<long long>(w)*h>=4096) {
    int geometryOk=0,topologyOk=0,extrusionOk=0;
    std::thread tasks[3];
    try {
      tasks[0]=std::thread([&]{try{geometryOk=geometry()?1:0;}catch(...){geometryOk=0;}});
      tasks[1]=std::thread([&]{try{topologyOk=topology()?1:0;}catch(...){topologyOk=0;}});
      tasks[2]=std::thread([&]{try{extrusionOk=extrusion()?1:0;}catch(...){extrusionOk=0;}});
    } catch(...) {
      for(auto& task:tasks) if(task.joinable()) task.join();
      return false;
    }
    for(auto& task:tasks) task.join();
    return geometryOk && topologyOk && extrusionOk;
  }
#endif
  return geometry() && topology() && extrusion();
}

int main(int argc, char** argv) {
  if (argc < 2) {
    std::cerr << "usage: konde_transform <output-dir>\n";
    return 2;
  }
  const std::string dir = argv[1];
  if(argc==7 && std::string(argv[2])=="--konde-window") {
    try {
      long args[4];
      for(int i=0;i<4;++i) {
        size_t used=0; const std::string s=argv[i+3];
        args[i]=std::stol(s,&used);
        if(used!=s.size()) return 2;
      }
      const auto edges=kondeWindow(args[0],args[1],args[2],args[3]);
      return exportProducts(dir,args[0],args[1],args[2],args[3],edges)?0:1;
    } catch(const std::exception& e) { std::cerr<<e.what()<<'\n'; return 2; }
  }
  if(argc!=2) return 2;
  const auto k=kondeWindow(0,0,4,4);
  const auto negative=kondeWindow(-1,-1,1,1);
  if(k.size()!=56 || negative.size()!=5 || negative.back().a.x!=-1 || negative.back().a.y!=-1 || negative.back().b.x!=0 || negative.back().b.y!=0) return 1;
  if(!exportProducts(dir,0,0,4,4,k)) return 1;
  const Fig square = {{0, 0}, {40, 0}, {40, 40}, {0, 40}};
  const long cx = 20;
  const long cy = 20;
  const bool polarityTwice = same(polMinus(polMinus(square)), square);
  const bool mirrorTwice = same(mirrorVertical(mirrorVertical(square, cx), cx), square);
  Fig turned = square;
  for (int i = 0; i < 4; i++) turned = rotate90(turned, cx, cy);
  const bool rotationFour = same(turned, square);
  const Fig expanded = scaleFrom(square, cx, cy, 2);
  const Fig retracted = contractHalf(expanded,cx,cy);
  const bool scaleInverse = same(retracted, square);
  const bool moveRoundTrip = same(moveBy(moveBy(square, 10, -5), -10, 5), square);
  const bool reverseTwice = same(reverseOrder(reverseOrder(square)), square);
  const Fig projected = projectHorizontal(square, cy);
  bool projectionLosesY = true;
  for (const Pt& p : projected) if (p.y != cy) projectionLosesY = false;
  const Fig rotated = rotate90(square, cx, cy);
  const Fig mirrored = mirrorVertical(rotated, cx);
  const Fig composed = moveBy(mirrored, 10, 0);
  const bool equilibrium = centroidX(rotated) == cx && centroidY(rotated) == cy
    && centroidX(mirrored) == cx && centroidY(mirrored) == cy;

  std::ofstream json(dir + "/transform.json");
  std::ofstream svg(dir + "/transform.svg");
  if (!json || !svg) {
    std::cerr << "unwritable\n";
    return 2;
  }
  json << "{\"schema_version\":\"1.0\",\"external_id\":\"kongo-math:formal-transform\","
       << "\"source\":\"longoka-games\",\"canon_write\":false,\"knowledge_status\":\"formal-primitive\","
       << "\"not\":[\"cosmogony\",\"founder-prescription\",\"demonstrated-physics\"],"
       << "\"consumer\":\"svg\",\"consumer_contract\":\"vectorcraft-svg-import\","
       << "\"input\":\"synthetic-square\",\"scale_parameter\":2,"
       << "\"operators\":[\"POL-\",\"MIR\",\"ROT\",\"SCALE\",\"INV\",\"PROJ\",\"MOV\",\"EQ\"],"
       << "\"invariants\":{\"polarity_twice\":" << (polarityTwice ? "true" : "false")
       << ",\"mirror_twice\":" << (mirrorTwice ? "true" : "false")
       << ",\"rotation_four\":" << (rotationFour ? "true" : "false")
       << ",\"scale_inverse\":" << (scaleInverse ? "true" : "false")
       << ",\"move_round_trip\":" << (moveRoundTrip ? "true" : "false")
       << ",\"reverse_twice\":" << (reverseTwice ? "true" : "false")
       << ",\"projection_loses_y\":" << (projectionLosesY ? "true" : "false")
       << ",\"centroid_preserved\":" << (equilibrium ? "true" : "false") << "},"
       << "\"composed_points\":\"" << points(composed) << "\"}\n";
  svg << "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"-10 -30 90 90\">\n"
      << "  <polyline points=\"" << points(square) << "\" fill=\"none\" stroke=\"#48615a\"/>\n"
      << "  <polyline points=\"" << points(composed) << "\" fill=\"none\" stroke=\"#17322b\"/>\n"
      << "</svg>\n";

  // Additive formal dynamics; historical receipt remains unchanged.
  std::ofstream dynamics(dir + "/dyadic-dynamics.json");
  std::ofstream dyadic(dir + "/dyadic-composition.svg");
  if (!dynamics || !dyadic) return 2;
  dynamics << "{\"schema_version\":\"1.0\",\"canon_write\":false,\"ai_calls\":0,"
           << "\"knowledge_status\":\"formal-primitive\",\"ratio\":2,\"dt\":1,\"states\":[";
  dyadic << "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"-150 -150 340 340\">\n";
  Fig state = square;
  Pt previous = state.front(), velocity = {0,0};
  const Transform expand = [=](const Fig& f){return scaleFrom(f,cx,cy,2);};
  const Transform contract = [=](const Fig& f){return contractHalf(f,cx,cy);};
  const Transform rotate = [=](const Fig& f){return rotate90(f,cx,cy);};
  const Transform retain = [](const Fig& f){return f;};
  const Transform move = [](const Fig& f){return moveBy(f,10,0);};
  const std::vector<Transform> cycle = {expand,expand,expand,retain,contract,contract,contract};
  const bool cycleReturn = same(compose(square,cycle),square);
  const bool orderMatters = !same(compose(square,{rotate,move}),compose(square,{move,rotate}));
  const Fig spiral = compose(square,{rotate,expand,rotate,expand});
  const bool spiralExpected = same(spiral,{{100,100},{-60,100},{-60,-60},{100,-60}});
  bool rejectsFraction = false;
  try { contractHalf({{cx+1,cy}},cx,cy); }
  catch (const std::domain_error&) { rejectsFraction = true; }
  bool valid = cycleReturn && orderMatters && spiralExpected && rejectsFraction;
  const long expectedX[] = {0,-20,-60,-140,-140,-60,-20,0};
  for (int step = 0; step <= 7; ++step) {
    const Pt position = state.front();
    const Pt nextVelocity = {position.x - previous.x, position.y - previous.y};
    if (step) dynamics << ',';
    dynamics << "{\"step\":" << step << ",\"points\":\"" << points(state)
             << "\",\"position\":[" << position.x << ',' << position.y << "],\"velocity\":";
    if (step == 0) dynamics << "null";
    else dynamics << '[' << nextVelocity.x << ',' << nextVelocity.y << ']';
    dynamics << ",\"acceleration\":";
    if (step < 2) dynamics << "null";
    else dynamics << '[' << nextVelocity.x-velocity.x << ',' << nextVelocity.y-velocity.y << ']';
    dynamics << '}';
    valid = valid && centroidX(state)==cx && centroidY(state)==cy && position.x==expectedX[step] && position.y==expectedX[step];
    if (step <= 3) {
      Fig closed = state;
      closed.push_back(state.front());
      dyadic << "<polyline points=\"" << points(closed)
             << "\" fill=\"none\" stroke=\"#17322b\"/>\n";
    }
    previous = position;
    velocity = nextVelocity;
    if (step < 7) state = cycle[step](state);
  }
  valid = valid && same(state,square);
  dynamics << "],\"composition_checks\":{\"cycle_return\":" << (cycleReturn?"true":"false")
           << ",\"order_matters\":" << (orderMatters?"true":"false")
           << ",\"spiral_expected\":" << (spiralExpected?"true":"false")
           << ",\"rejects_fraction\":" << (rejectsFraction?"true":"false")
           << "},\"invariants\":{\"center_preserved_and_exact_return\":"
           << (valid ? "true" : "false") << "}}\n";
  dyadic << "</svg>\n";
  dynamics.close(); dyadic.close();
  if (!dynamics || !dyadic) return 2;
  if (!valid) return 1;


  // Formal scalar signal and opposing vector interactions, no physical units.
  const double pi = std::acos(-1.0);
  const auto wave = [=](double amplitude,double phase,double t,double x) {
    return kongo_math::Wave{amplitude,1.0/8,phase,x}.at(t);
  };
  const auto near = [](double a,double b){return std::abs(a-b)<1e-10;};
  bool rhythm = true, cancellation = true, propagation = true, amplitude = true;
  std::ofstream signals(dir + "/dyadic-signals.json");
  if (!signals) return 2;
  signals << "{\"schema_version\":\"1.0\",\"canon_write\":false,\"ai_calls\":0,"
          << "\"model\":\"formal-discrete-signal\",\"period_steps\":8,\"samples\":[";
  for (int t=0;t<=16;++t) {
    const double a = wave(2,0,t,0), b = wave(2,pi,t,0);
    rhythm = rhythm && near(a,wave(2,0,t+8,0));
    cancellation = cancellation && near(a+b,0);
    propagation = propagation && near(wave(2,0,t,1),wave(2,0,t-1,0));
    amplitude = amplitude && near(wave(4,0,t,0),2*a) && near(wave(1,0,t,0),a/2);
    if(t) signals << ',';
    signals << "{\"step\":" << t << ",\"positive\":" << a << ",\"opposite\":" << b
            << ",\"amplified\":" << wave(4,0,t,0) << ",\"attenuated\":" << wave(1,0,t,0)
            << ",\"propagated\":" << wave(2,0,t,1) << '}';
  }
  const auto resultant = [](Pt a,Pt b){return Pt{a.x+b.x,a.y+b.y};};
  const Pt balanced = resultant({8,0},{-8,0});
  const Pt resisted = resultant({8,0},{-2,0});
  const bool interaction = balanced.x==0 && balanced.y==0 && resisted.x==6 && resisted.y==0;
  signals << "],\"interaction\":{\"opposed_resultant\":[" << balanced.x << ',' << balanced.y
          << "],\"resisted_resultant\":[" << resisted.x << ',' << resisted.y << "]},\"checks\":{"
          << "\"periodicity\":" << (rhythm?"true":"false")
          << ",\"phase_cancellation\":" << (cancellation?"true":"false")
          << ",\"propagation_delay\":" << (propagation?"true":"false")
          << ",\"dyadic_amplitude\":" << (amplitude?"true":"false")
          << ",\"vector_resultant\":" << (interaction?"true":"false") << "}}\n";
  signals.close();
  if (!signals) return 2;
  if (!rhythm || !cancellation || !propagation || !amplitude || !interaction) return 1;

  if (!polarityTwice || !mirrorTwice || !rotationFour || !scaleInverse || !moveRoundTrip
      || !reverseTwice || !projectionLosesY || !equilibrium) {
    return 1;
  }
  return 0;
}
