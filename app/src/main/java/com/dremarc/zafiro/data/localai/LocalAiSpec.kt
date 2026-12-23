package com.dremarc.zafiro.data.localai

data class LocalModelSpec(
    val id: String,
    val label: String,
    val file: String,
    val url: String,
    val size: Long,
    val sha256: String,
    val ramNeeded: Long,
)

object LocalAiSpec {
    const val ENGINE_URL = "https://github.com/ggml-org/llama.cpp/releases/download/b13665/llama-b13665-bin-android-arm64.tar.gz"
    const val ENGINE_SIZE = 88_953_306L
    const val ENGINE_SHA256 = "0056cc65b99eb80d19df451495b93b3c006b228c36e5ce480e22f7c3f0b28098"
    const val ENGINE_PREFIX = "llama-b13665/"
    const val ENGINE_VERSION = "b13665"
    const val SERVER = "llama-server"
    const val ENGINE_UNPACKED_SIZE = 310_000_000L

    val ENGINE_FILES: Map<String, String> = mapOf(
        SERVER to "db82377125f69e87c06b402bba1af072e2a4c4cc9945946e4d6378cc213a84d7",
        "libllama-server-impl.so" to "0a302b8283318b854e9311149d0ba247ff650c1dd56bfecdfdc6c5c5ce855afd",
        "libllama-common.so" to "e6d84c682569c36c2ebf69ac3e9de9f90e3d52b83d101a39100ea473e94a7c4e",
        "libmtmd.so" to "9f65e26f28a74d234d922a83e024673a031446defd1f7e3666279fadc6c69ff7",
        "libllama.so" to "11195c8c52a1296fe75e800e72b918f30c677158f26896ba287a68c61ca238ec",
        "libggml.so" to "6cf3a6f4b3b0502aad5714fe96f5ec3376747978f0fd18dbb5727195c0cbe6c2",
        "libggml-base.so" to "b78921c1b096a6310aabcbb2eb054e653f4904a548c2b49b6a1ad5bc036e608d",
        "libggml-cpu-android_armv8.0_1.so" to "0ea07f695480e65ebcec6d06b418affbbcca8b8ea2f7df349a96547a9d440305",
        "libggml-cpu-android_armv8.2_1.so" to "af9eeced3e3aada26612dbdfe46e226e393fb7829fbc4e2fca08ddb56c459bd0",
        "libggml-cpu-android_armv8.2_2.so" to "a39b69cdec50e7815e2cd9708e757bf24b969e3c64b3af259e022e18bff86b82",
        "libggml-cpu-android_armv8.6_1.so" to "fa6dae5abfd4a5b654caa44153a90fcb2678684ca2ca6a43bb8466b5ec3bbd17",
        "libggml-cpu-android_armv9.0_1.so" to "7986d78ad32235fd219d66fed0a7ea7589d05ad293e2364774f5809c2843dbe0",
        "libggml-cpu-android_armv9.2_1.so" to "a056505e3bb387e07c0c609c0c9497cfc19c2f3e8817c900b3abedff47d87122",
        "libggml-cpu-android_armv9.2_2.so" to "2e6eb5144d93a1d158d359c0932eaba18434ed0ec30f16c6ca206ba4d3dc416d",
    )

    val SMALL = LocalModelSpec(
        id = "0.8b",
        label = "Qwen3.5-0.8B",
        file = "Qwen3.5-0.8B-Q4_K_M.gguf",
        url = "https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/resolve/6ab461498e2023f6e3c1baea90a8f0fe38ab64d0/Qwen3.5-0.8B-Q4_K_M.gguf",
        size = 532_517_120L,
        sha256 = "bd258782e35f7f458f8aced1adc053e6e92e89bc735ba3be89d38a06121dc517",
        ramNeeded = 1_100_000_000L,
    )

    val LARGE = LocalModelSpec(
        id = "2b",
        label = "Qwen3.5-2B",
        file = "Qwen3.5-2B-Q4_K_M.gguf",
        url = "https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/resolve/f6d5376be1edb4d416d56da11e5397a961aca8ae/Qwen3.5-2B-Q4_K_M.gguf",
        size = 1_280_835_840L,
        sha256 = "aaf42c8b7c3cab2bf3d69c355048d4a0ee9973d48f16c731c0520ee914699223",
        ramNeeded = 2_100_000_000L,
    )

    val MODELS = listOf(SMALL, LARGE)

    fun model(id: String?): LocalModelSpec = MODELS.firstOrNull { it.id == id } ?: SMALL
}
