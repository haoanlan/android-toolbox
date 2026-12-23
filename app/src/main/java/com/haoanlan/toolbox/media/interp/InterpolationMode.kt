package com.haoanlan.toolbox.media.interp

/** Where a mode runs: OpenGL ES shaders only, or a neural network through LiteRT. */
enum class ModeFamily { CLASSIC, AI }

enum class InterpolationMode(
    val family: ModeFamily,
    val experimental: Boolean,
) {
    DUPLICATE(ModeFamily.CLASSIC, experimental = false),
    BLEND(ModeFamily.CLASSIC, experimental = false),
    BLOCK_MATCHING(ModeFamily.CLASSIC, experimental = false),
    MOTION_ADAPTIVE(ModeFamily.CLASSIC, experimental = true),
    BLOCK_MATCHING_OBMC(ModeFamily.CLASSIC, experimental = true),
    MC_MEDIAN(ModeFamily.CLASSIC, experimental = true),
    OPTICAL_FLOW(ModeFamily.CLASSIC, experimental = true),
    PHASE_BASED(ModeFamily.CLASSIC, experimental = true),
    SPLATTING(ModeFamily.CLASSIC, experimental = true),
    RIFE(ModeFamily.AI, experimental = true),
    FILM(ModeFamily.AI, experimental = true),
    ;

    companion object {
        val DEFAULT = BLOCK_MATCHING
    }
}
