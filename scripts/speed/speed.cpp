// Speed of the big Hebrew model by cores, without the phone: scripts/speed/run.sh MODEL_DIR TEXT_FILE [CORES...]
// MODEL_DIR holds heen-opus-big-model.bin, heen-opus-big-src.spm, heen-opus-big-trg.spm (release models-v3-heen-big).
// Each line of TEXT_FILE is a message. For each count of cores: every message alone, then all in one batch.
#include <chrono>
#include <fstream>
#include <iostream>
#include "tensors/cpu/ruy_threads.h"
#include "translator/parser.h"
#include "translator/response_options.h"
#include "translator/service.h"
#include "translator/translation_model.h"

using namespace marian::bergamot;

int main(int argc, char** argv) {
  if (argc < 3) { std::cerr << "speed MODEL_DIR TEXT_FILE [CORES...]\n"; return 2; }
  std::string d = argv[1];
  // as in the app (Engine.config) for the big model
  std::string cfg = "models: [" + d + "/heen-opus-big-model.bin]\nvocabs: [" + d + "/heen-opus-big-src.spm, " + d +
      "/heen-opus-big-trg.spm]\nbeam-size: 1\nnormalize: 1.0\nword-penalty: 0\nmax-length-break: 128\n"
      "mini-batch-words: 1024\nworkspace: 128\nmax-length-factor: 3.0\nskip-cost: true\ncpu-threads: 0\nquiet: true\n"
      "quiet-translation: true\ngemm-precision: int8shiftAll\nalignment: soft\n";
  std::vector<std::string> lines;
  std::ifstream f(argv[2]);
  for (std::string l; std::getline(f, l);) if (!l.empty()) lines.push_back(l);
  std::vector<int> cores;
  for (int i = 3; i < argc; i++) cores.push_back(std::atoi(argv[i]));
  if (cores.empty()) cores = {1, 2, 4};

  BlockingService::Config c;
  c.cacheSize = 0;
  c.logger.level = "off";
  BlockingService service(c);
  auto model = std::make_shared<TranslationModel>(parseOptionsFromString(cfg, false), 1);
  ResponseOptions o;
  o.alignment = false;
  o.qualityScores = false;
  auto ms = [](auto a, auto b) { return std::chrono::duration<double, std::milli>(b - a).count(); };
  service.translateMultiple(model, {lines[0]}, {o});  // warm up
  std::cout << lines.size() << " messages\n";
  for (int n : cores) {
    marian::cpu::ruyThreads().store(n);
    auto t0 = std::chrono::steady_clock::now();
    for (auto& x : lines) service.translateMultiple(model, {x}, {o});
    auto t1 = std::chrono::steady_clock::now();
    std::vector<ResponseOptions> os(lines.size(), o);
    auto all = lines;
    service.translateMultiple(model, std::move(all), os);
    auto t2 = std::chrono::steady_clock::now();
    std::cout << "cores " << n << ": one by one " << (int)ms(t0, t1) << " ms, one batch " << (int)ms(t1, t2) << " ms\n";
  }
}
