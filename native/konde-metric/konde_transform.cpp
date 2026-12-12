#include <fstream>
#include <cmath>
#include <functional>
#include <stdexcept>
#include <iostream>
#include <sstream>
#include <string>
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
  for (const Pt& p : fig) out.push_back({-p.x, -p.y});
  return out;
}

static Fig mirrorVertical(const Fig& fig, long cx) {
  Fig out;
  for (const Pt& p : fig) out.push_back({2 * cx - p.x, p.y});
  return out;
}

static Fig rotate90(const Fig& fig, long cx, long cy) {
  Fig out;
  for (const Pt& p : fig) {
    const long dx = p.x - cx;
    const long dy = p.y - cy;
    out.push_back({cx - dy, cy + dx});
  }
  return out;
}

static Fig scaleFrom(const Fig& fig, long cx, long cy, long factor) {
  Fig out;
  for (const Pt& p : fig) {
    out.push_back({cx + factor * (p.x - cx), cy + factor * (p.y - cy)});
  }
  return out;
}

static Fig moveBy(const Fig& fig, long dx, long dy) {
  Fig out;
  for (const Pt& p : fig) out.push_back({p.x + dx, p.y + dy});
  return out;
}

static Fig reverseOrder(const Fig& fig) {
  Fig out;
  for (auto it = fig.rbegin(); it != fig.rend(); ++it) out.push_back(*it);
  return out;
}

static Fig projectHorizontal(const Fig& fig, long cy) {
  Fig out;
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

int main(int argc, char** argv) {
  if (argc < 2) {
    std::cerr << "usage: konde_transform <output-dir>\n";
    return 2;
  }
  const std::string dir = argv[1];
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
    return amplitude * std::sin(2*pi*(t-x)/8 + phase);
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
