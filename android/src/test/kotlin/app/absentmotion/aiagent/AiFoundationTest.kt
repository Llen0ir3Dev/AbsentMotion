package app.absentmotion.aiagent

import app.absentmotion.aiagent.context.ProjectContextBuilder
import app.absentmotion.aiagent.core.AiChatMessage
import app.absentmotion.aiagent.core.AiChatRequest
import app.absentmotion.aiagent.core.AiProviderConfig
import app.absentmotion.aiagent.core.AiProviderType
import app.absentmotion.aiagent.core.OpenAiCompatibleProvider
import app.absentmotion.aiagent.planner.AiEditPlan
import app.absentmotion.aiagent.planner.AiPlanner
import app.absentmotion.aiagent.tools.EditorTool
import app.absentmotion.aiagent.tools.EditorToolRegistry
import app.absentmotion.aiagent.tools.ToolArg
import app.absentmotion.aiagent.tools.ToolResult
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiFoundationTest {

    @Test
    fun configNormalizesAndRedactsSecret() {
        val config = AiProviderConfig(
            provider = AiProviderType.OPENROUTER,
            endpoint = " https://example.com/v1/chat/completions ",
            model = " openai/gpt-test ",
            apiKey = "secret-key",
            temperature = 9.0,
            maxTokens = 999999,
            timeoutMs = 10L,
        ).normalized()

        assertEquals("https://example.com/v1/chat/completions", config.endpoint)
        assertEquals("openai/gpt-test", config.model)
        assertEquals(2.0, config.temperature, 0.0001)
        assertEquals(8192, config.maxTokens)
        assertEquals(5000L, config.timeoutMs)
        assertTrue(config.isConfigured())

        val json = config.toJson(includeSecret = false)
        assertFalse(json.has("apiKey"))
        val redacted = config.redacted()
        assertTrue(redacted.getBoolean("hasApiKey"))

        val restored = AiProviderConfig.fromJson(json, apiKey = "secret-key")
        assertEquals("secret-key", restored.apiKey)
        assertEquals(config.model, restored.model)
    }

    @Test
    fun providerBuildsOpenAiCompatibleRequest() {
        val provider = OpenAiCompatibleProvider()
        val config = AiProviderConfig(
            provider = AiProviderType.NVIDIA,
            endpoint = "https://integrate.api.nvidia.com/v1/chat/completions",
            model = "meta/llama-test",
            apiKey = "k",
            temperature = 0.4,
            maxTokens = 321,
        )
        val request = AiChatRequest(
            messages = listOf(AiChatMessage("system", "s"), AiChatMessage("user", "u")),
        )
        val body = provider.buildRequestBody(config, request, stream = false)

        assertEquals("meta/llama-test", body.getString("model"))
        assertEquals(0.4, body.getDouble("temperature"), 0.0001)
        assertEquals(321, body.getInt("max_tokens"))
        assertFalse(body.getBoolean("stream"))
        assertEquals("system", body.getJSONArray("messages").getJSONObject(0).getString("role"))
    }

    @Test
    fun providerParsesCompletionAndError() {
        val provider = OpenAiCompatibleProvider()
        val completion = JSONObject(
            """
            {"choices":[{"message":{"content":"hello plan","tool_calls":[{"id":"c1","function":{"name":"inspect_project","arguments":"{}"}}]}}],"usage":{"prompt_tokens":10,"completion_tokens":5,"total_tokens":15}}
            """.trimIndent()
        )
        val response = provider.parseCompletion(completion)
        assertEquals("hello plan", response.text)
        assertEquals(1, response.toolCalls.size)
        assertEquals("inspect_project", response.toolCalls[0].name)
        assertEquals(15, response.usage.totalTokens)

        val err = provider.parseProviderError("""{"error":{"message":"bad key"}}""", 401)
        assertEquals("bad key", err)
    }

    @Test
    fun toolRegistryValidatesArgsAndExecutes() {
        val tool = object : EditorTool() {
            override val name = "echo"
            override val description = "echo"
            override val args = listOf(ToolArg("text", "string", "text", required = true))
            override fun run(input: JSONObject): ToolResult = ToolResult(true, input.getString("text"))
        }
        val registry = EditorToolRegistry(listOf(tool))

        val missing = registry.execute("echo", JSONObject())
        assertFalse(missing.ok)
        assertTrue(missing.error!!.contains("Missing required argument"))

        val unknown = registry.execute("echo", JSONObject().put("text", "hi").put("x", 1))
        assertFalse(unknown.ok)
        assertTrue(unknown.error!!.contains("Unknown argument"))

        val ok = registry.execute("echo", JSONObject().put("text", "hi"))
        assertTrue(ok.ok)
        assertEquals("hi", ok.data)

        val badName = registry.execute("nope", JSONObject())
        assertFalse(badName.ok)
    }

    @Test
    fun plannerExtractsJsonAndValidatesPlan() {
        val json = AiPlanner.extractJsonObject("```json\n{\"objective\":\"x\",\"summary\":\"s\",\"operations\":[]}\n```")
        assertNotNull(json)
        assertEquals("x", json!!.getString("objective"))

        val plan = AiEditPlan.fromJson(
            JSONObject(
                """
                {"objective":"Inspect project","summary":"ok","operations":[{"tool":"inspect_project","args":{},"reason":"context"}],"assumptions":[],"risks":[]}
                """.trimIndent()
            )
        )
        val registry = EditorToolRegistry(listOf(object : EditorTool() {
            override val name = "inspect_project"
            override val description = "inspect"
            override fun run(input: JSONObject): ToolResult = ToolResult(true, JSONObject())
        }))
        val planner = AiPlanner(provider = OpenAiCompatibleProvider())
        val validation = planner.validate(plan, registry)
        assertTrue(validation.valid)
        assertTrue(validation.errors.isEmpty())

        val bad = AiEditPlan.fromJson(JSONObject("""{"objective":"x","operations":[{"tool":"missing_tool","args":{}}]}"""))
        val badValidation = planner.validate(bad, registry)
        assertFalse(badValidation.valid)
        assertTrue(badValidation.errors.any { it.contains("unknown tool") })
    }

    @Test
    fun contextBuilderReadsActualScene() {
        val scene = Scene.create("Demo", 1920, 1080, 30, 0xFF000000.toInt()).let { base ->
            base.add(
                app.absentmotion.model.Layer(
                    XmlNode(
                        "shape",
                        linkedMapOf(
                            "id" to "1",
                            "label" to "Rect 1",
                            "startTime" to "0",
                            "endTime" to "3000",
                            "fillType" to "color",
                        ),
                        listOf(
                            XmlNode("transform", children = listOf(XmlNode("location", mapOf("value" to "960.0,540.0,0.0")))),
                            XmlNode("fillColor", mapOf("value" to "#ffffffff")),
                        ),
                    )
                )
            )
        }
        val ctx = ProjectContextBuilder()
        val project = ctx.inspectScene(scene)
        assertEquals("Demo", project.getString("title"))
        assertEquals(1920, project.getInt("width"))
        assertEquals(1080, project.getInt("height"))
        assertEquals(30, project.getInt("fps"))
        assertEquals(1, project.getInt("layerCount"))

        val clips = ctx.getClips(scene)
        assertEquals(1, clips.length())
        val clip = clips.getJSONObject(0)
        assertEquals("shape", clip.getString("kind"))
        assertEquals("Rect 1", clip.getString("label"))
        assertEquals(3000, clip.getInt("durationMs"))
    }
}
