package agent;

import com.anthropic.models.beta.messages.BetaContentBlockParam;
import com.anthropic.models.beta.messages.BetaToolResultBlockParam;
import com.anthropic.models.beta.messages.BetaToolUseBlock;
import java.math.BigDecimal;

/** Runs one tool_use block and wraps the outcome as a tool_result block. */
final class ToolExecutor {

    private ToolExecutor() {}

    static BetaContentBlockParam run(BetaToolUseBlock toolUse) {
        try {
            return result(toolUse.id(), dispatch(toolUse), false);
        } catch (RuntimeException e) {
            // Report the failure to the model instead of crashing, so it can react.
            System.err.println("Tool " + toolUse.name() + " failed: " + e);
            return result(toolUse.id(), "Tool execution failed: " + e.getMessage(), true);
        }
    }

    private static String dispatch(BetaToolUseBlock toolUse) {
        return switch (toolUse.name()) {
            case "calculator" -> calculate(toolUse.input(Calculator.class));
            case "read_file" -> toolUse.input(ReadFile.class).execute();
            case "search_files" -> toolUse.input(SearchFiles.class).execute();
            default -> throw new IllegalArgumentException("unknown tool: " + toolUse.name());
        };
    }

    private static String calculate(Calculator calculator) {
        // Plain notation: 97408265472 rather than 9.7408265472E10.
        return BigDecimal.valueOf(calculator.execute()).stripTrailingZeros().toPlainString();
    }

    private static BetaContentBlockParam result(String toolUseId, String content, boolean isError) {
        return BetaContentBlockParam.ofToolResult(BetaToolResultBlockParam.builder()
                .toolUseId(toolUseId)
                .content(content)
                .isError(isError)
                .build());
    }
}
