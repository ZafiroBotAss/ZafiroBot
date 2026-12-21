package com.dremarc.zafiro.data.linux

import com.dremarc.zafiro.domain.model.AppSettings
import com.dremarc.zafiro.domain.model.FreeProvider

/** Agentes de IA que se instalan en la Terminal con npm, desde sus paquetes oficiales. */
enum class AiTool(val label: String, val command: String, val npmPackage: String) {
    OPENCODE("OpenCode", "opencode", "opencode-ai"),
    GEMINI("Gemini CLI", "gemini", "@google/gemini-cli"),
    CODEX("Codex CLI", "codex", "@openai/codex"),
    QWEN("Qwen Code", "qwen", "@qwen-code/qwen-code"),
}

/**
 * Primera clave de cada proveedor de Ajustes como variable de entorno para la Terminal, solo si el usuario lo activó.
 * La de Anthropic nunca se pasa: cambiaría Claude Code a cobro por API.
 */
fun terminalKeys(settings: AppSettings): Map<String, String> {
    if (!settings.terminalKeys) return emptyMap()
    return providerKeys(settings)
}

/** Primera clave activa de cada proveedor como variable de entorno, sin mirar el ajuste de la Terminal. */
fun providerKeys(settings: AppSettings): Map<String, String> {
    return FreeProvider.values().mapNotNull { provider ->
        val key = settings.freeAi[provider]?.activeKeys?.firstOrNull()
        if (key == null) null else provider.envName to key
    }.toMap()
}

internal val FreeProvider.envName: String
    get() = when (this) {
        FreeProvider.GROQ -> "GROQ_API_KEY"
        FreeProvider.GEMINI -> "GEMINI_API_KEY"
        FreeProvider.NVIDIA -> "NVIDIA_API_KEY"
        FreeProvider.OPENROUTER -> "OPENROUTER_API_KEY"
        FreeProvider.GROK -> "XAI_API_KEY"
        FreeProvider.OPENAI -> "OPENAI_API_KEY"
        FreeProvider.MISTRAL -> "MISTRAL_API_KEY"
        FreeProvider.DEEPSEEK -> "DEEPSEEK_API_KEY"
        FreeProvider.CEREBRAS -> "CEREBRAS_API_KEY"
        // llama-server lee esta variable como --api-key (según la documentación de llama.cpp; sin probar).
        FreeProvider.LOCAL -> "LLAMA_API_KEY"
    }

/** Instala Node (si falta o es antiguo) verificando su SHA-256 publicado, y luego la herramienta. */
internal fun toolInstallScript(tool: AiTool): String = """
    set -e
    if ! command -v node >/dev/null 2>&1 || ! node -e 'process.exit(parseInt(process.versions.node) >= 22 ? 0 : 1)'; then
      cd /tmp
      curl -fsSL -o node.tar.gz ${LinuxSources.NODE_URL}
      echo "${LinuxSources.NODE_SHA256}  node.tar.gz" | sha256sum -c -
      tar -xzf node.tar.gz -C /usr/local --strip-components=1 --no-same-owner
      rm -f node.tar.gz
    fi
    npm install -g --no-fund --no-audit ${tool.npmPackage}
    ${tool.command} --version
""".trimIndent()
