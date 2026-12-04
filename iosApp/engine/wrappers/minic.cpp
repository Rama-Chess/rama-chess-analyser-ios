// minic inside the app: its own main() renamed, nothing else changed (source + Fathom submodule fetched by fetch-engines.sh).
// Net: from a file, UCI option NNUEFile (built without EMBEDDEDNNUEPATH / FORCEEMBEDDEDNNUE); without it Minic uses its
// hand-made evaluation.
#define main rc_minic_main_impl
#include "../minic/Source/minic.cpp"
#undef main

namespace {
// DynamicConfig holds Minic's options as process-wide globals. A 2nd main() run must start from the defaults again,
// so the first run saves them and every later run puts them back. (Compile error here = the upstream list changed.)
#define RC_MINIC_CONFIG(X) \
    X(mateFinder) X(disableTT) X(ttSizeMb) X(ttPawnSizeMb) X(fullXboardOutput) X(debugMode) X(minOutputLevel) \
    X(debugFile) X(level) X(randomOpen) X(threads) X(syzygyPath) X(FRC) X(DFRC) X(UCIPonder) X(multiPV) X(contempt) \
    X(contemptMG) X(limitStrength) X(strength) X(nodesBasedLevel) X(useNNUE) X(forceNNUE) X(NNUEFile) X(NNUEScaling) \
    X(NNUEThreshold) X(NNUEThreshold2) X(genFen) X(pgnOut) X(genFenDepth) X(genFenDepthEG) X(randomPly) X(moveOverHead) \
    X(armageddon) X(antichess) X(withWDL) X(bongCloud) X(anarchy) X(badCapLimit) X(chessvariant) X(opponent) \
    X(ratingAdv) X(ratingAdvReceived) X(ratingFactor) X(styleComplexity) X(styleMaterial) X(stylePositional) \
    X(styleDevelopment) X(styleMobility) X(styleAttack) X(stylePawnStruct) X(styleForwardness) X(stylized)
struct RcMinicDefaults {
#define X(n) decltype(DynamicConfig::n) n = DynamicConfig::n;
    RC_MINIC_CONFIG(X)
#undef X
    void restore() const {
#define X(n) DynamicConfig::n = n;
        RC_MINIC_CONFIG(X)
#undef X
    }
};
}  // namespace

extern "C" int rc_minic_main(int argc, char *argv[]) {
    static const RcMinicDefaults defaults;   // taken before the first run changes anything
    defaults.restore();
    return rc_minic_main_impl(argc, argv);
}
