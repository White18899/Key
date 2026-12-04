#pragma once

#include <string>
#include <vector>

namespace localkey {

struct SpellCandidate {
    std::string term;
    int edit_distance;
    double score;
};

/**
 * Native C++ interface placeholder for SymSpell + KenLM (.klm) scoring.
 * Full binary KenLM mmap loader attaches here in Phase 3/6 alongside NDK builds.
 */
class NativeSpellEngine {
public:
    bool is_ready() const { return ready_; }
    void mark_ready(bool ready) { ready_ = ready; }

private:
    bool ready_ = false;
};

} // namespace localkey
