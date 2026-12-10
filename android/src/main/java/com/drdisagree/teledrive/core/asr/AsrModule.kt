package com.drdisagree.teledrive.core.asr

import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

/** Koin bindings for the on-device AI subtitle (聽譯) pipeline. */
val asrModule = module {
    singleOf(::AsrModelManager)
    singleOf(::AsrSubtitleController)
}
