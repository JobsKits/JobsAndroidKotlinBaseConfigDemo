package com.jobs.androidkotlin.shell

public interface ShellColorRoles {
    val dark: Boolean
    val surface: Int
    val pressed: Int get() = if (dark) 0x448cbdff else 0x22005fc7
    val plainBackground: Int get() = if (dark) 0xff101012.toInt() else surface
    val groupBackground: Int get() = if (dark) 0xff222225.toInt() else 0xfff0f0f6.toInt()
    val matchBackground: Int get() = if (dark) 0xff55555c.toInt() else 0xffffde69.toInt()
    val matchText: Int get() = if (dark) -1 else 0xff211900.toInt()
    val homeAccent: Int get() = if (dark) 0xffffc58e.toInt() else 0xff853c00.toInt()
    val homeSelection: Int get() = if (dark) 0xff482d1b.toInt() else 0xfffff1df.toInt()
    val homeCard: Int get() = if (dark) 0xff302639.toInt() else 0xfff4ecfa.toInt()
    val homeSupporting: Int get() = if (dark) 0xffd0c4d8.toInt() else 0xff594b65.toInt()
    val containerSecondary: Int get() = if (dark) 0xff1c1c1e.toInt() else 0xfff2f2f7.toInt()
    val panelRipple: Int get() = if (dark) 0x40ffffff else 0x26000000
}

public data class ShellColors(
    val background: Int, override val surface: Int, val text: Int, val muted: Int, val line: Int,
    val accent: Int, val onAccent: Int, val danger: Int, override val dark: Boolean
) : ShellColorRoles {
    companion object {
        private fun rgb(value: Long) = (0xff000000 or value).toInt()
        val day = ShellColors(rgb(0xf3f4f9), rgb(0xffffff), rgb(0x191a21), rgb(0x565d6c),
            rgb(0xd9dde7), rgb(0x1561c7), rgb(0xffffff), rgb(0xac2030), false)
        val night = ShellColors(rgb(0x11141c), rgb(0x1e2430), rgb(0xf2f4fa), rgb(0xb9c3d3),
            rgb(0x3d4656), rgb(0x8fb9ff), rgb(0x141c2d), rgb(0xff8e99), true)
    }
}
