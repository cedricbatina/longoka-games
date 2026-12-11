#include <chrono>
#include <cstdlib>
#include <fstream>
#include <iostream>
#include <sstream>
#include <string>
#include <cctype>

// Mesure la grille des glyphes Konde déjà publiés.
// Le facteur 5:1 reste une hypothèse : ce programme ne l'adopte pas.

static bool pullNumber(const std::string& text, size_t& i, long& value) {
  while (i < text.size() && !std::isdigit(static_cast<unsigned char>(text[i]))) i++;
  if (i >= text.size()) return false;
  value = 0;
  while (i < text.size() && std::isdigit(static_cast<unsigned char>(text[i]))) {
    value = value * 10 + (text[i] - '0');
    i++;
  }
  return true;
}

struct Metric {
  long coordinates = 0;
  long multipleOf5 = 0;
  long multipleOf40 = 0;
  long multipleOf400 = 0;
};

static void add(Metric& metric, long value) {
  metric.coordinates++;
  if (value % 5 == 0) metric.multipleOf5++;
  if (value % 40 == 0) metric.multipleOf40++;
  if (value % 400 == 0) metric.multipleOf400++;
}

static Metric measure(const std::string& source) {
  Metric metric;
  const std::string pointsKey = "points=\"";
  const std::string attrs[] = {"x1=\"", "y1=\"", "x2=\"", "y2=\"", "cx=\"", "cy=\""};
  size_t cursor = 0;
  while ((cursor = source.find(pointsKey, cursor)) != std::string::npos) {
    size_t start = cursor + pointsKey.size();
    size_t end = source.find('"', start);
    if (end == std::string::npos) break;
    size_t i = start;
    long value = 0;
    while (i < end && pullNumber(source, i, value)) add(metric, value);
    cursor = end + 1;
  }
  for (const std::string& key : attrs) {
    cursor = 0;
    while ((cursor = source.find(key, cursor)) != std::string::npos) {
      size_t i = cursor + key.size();
      long value = 0;
      if (pullNumber(source, i, value)) add(metric, value);
      cursor = i;
    }
  }
  return metric;
}

int main(int argc, char** argv) {
  const auto processStarted = std::chrono::steady_clock::now();
  if (argc < 2) {
    std::cerr << "usage: konde_metric <glyph-bundle> [repeats]\n";
    return 2;
  }
  std::ifstream input(argv[1], std::ios::binary);
  if (!input) {
    std::cerr << "unreadable\n";
    return 2;
  }
  std::ostringstream buffer;
  buffer << input.rdbuf();
  std::string source = buffer.str();
  const auto inputBytes = static_cast<long long>(source.size());
  for (size_t escaped = source.find("\\\""); escaped != std::string::npos; escaped = source.find("\\\"", escaped)) {
    source.replace(escaped, 2, "\"");
  }
  int repeats = argc > 2 ? std::atoi(argv[2]) : 1;
  if (repeats < 1) repeats = 1;
  Metric metric;
  const auto computeStarted = std::chrono::steady_clock::now();
  for (int i = 0; i < repeats; i++) metric = measure(source);
  const auto computeUs = std::chrono::duration_cast<std::chrono::microseconds>(
    std::chrono::steady_clock::now() - computeStarted).count();
  const auto processUs = std::chrono::duration_cast<std::chrono::microseconds>(
    std::chrono::steady_clock::now() - processStarted).count();
  std::cout << "{\"schema_version\":\"1.0\",\"external_id\":\"konde:metric-simulation\","
            << "\"source\":\"longoka-games\",\"canon_write\":false,\"hypothesis_status\":\"not-canon\","
            << "\"coordinates\":" << metric.coordinates << ",\"multiple_of_5\":" << metric.multipleOf5
            << ",\"multiple_of_40\":" << metric.multipleOf40 << ",\"multiple_of_400\":" << metric.multipleOf400
            << ",\"repeats\":" << repeats << ",\"input_bytes\":" << inputBytes
            << ",\"compute_us\":" << computeUs << ",\"process_us\":" << processUs << "}\n";
  return 0;
}
