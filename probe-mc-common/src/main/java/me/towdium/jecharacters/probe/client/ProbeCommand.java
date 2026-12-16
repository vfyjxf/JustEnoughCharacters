package me.towdium.jecharacters.probe.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import me.towdium.jecharacters.probe.model.ProbeReport;
import me.towdium.jecharacters.probe.model.ProbeReport.CandidateRuntimeResult;
import me.towdium.jecharacters.probe.runtime.ProbeRuntime;
import me.towdium.jecharacters.probe.runtime.ProbeRuntimeEngine;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

/**
 * Loader-neutral Brigadier client command {@code /jechprobe}.
 */
public final class ProbeCommand {

    private ProbeCommand() {
    }

    @SuppressWarnings("unchecked")
    public static <T> LiteralArgumentBuilder<T> build() {
        LiteralArgumentBuilder<SharedSuggestionProvider> root = literal("jechprobe")
                .executes(ctx -> printStatus())
                .then(literal("status").executes(ctx -> printStatus()))
                .then(literal("start")
                        .executes(ctx -> startSession(""))
                        .then(argument("label", StringArgumentType.greedyString())
                                .executes(ctx -> startSession(StringArgumentType.getString(ctx, "label")))))
                .then(literal("stop").executes(ctx -> stopSession()))
                .then(literal("export").executes(ctx -> {
                    ProbeClientBridge.exportAndNotify();
                    return 1;
                }))
                .then(literal("mode")
                        .then(literal("active").executes(ctx -> setMode(true)))
                        .then(literal("observe").executes(ctx -> setMode(false))))
                .then(literal("toggle")
                        .then(argument("id", IntegerArgumentType.integer(1))
                                .executes(ctx -> toggleCandidate(IntegerArgumentType.getInteger(ctx, "id")))))
                .then(literal("confirm")
                        .then(literal("yes")
                                .executes(ctx -> confirm(true, ""))
                                .then(argument("note", StringArgumentType.greedyString())
                                        .executes(ctx -> confirm(true, StringArgumentType.getString(ctx, "note")))))
                        .then(literal("no")
                                .executes(ctx -> confirm(false, ""))
                                .then(argument("note", StringArgumentType.greedyString())
                                        .executes(ctx -> confirm(false, StringArgumentType.getString(ctx, "note"))))));
        return (LiteralArgumentBuilder<T>) root;
    }

    private static LiteralArgumentBuilder<SharedSuggestionProvider> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    private static <A> RequiredArgumentBuilder<SharedSuggestionProvider, A> argument(String name, com.mojang.brigadier.arguments.ArgumentType<A> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }

    private static int printStatus() {
        ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
        ProbeReport r = engine.buildReport();
        ProbeClientBridge.printChat(Component.literal("[JECh Probe] Status: ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal(r.probeId + " | mode=" + r.summary.globalMode
                        + " | session=" + (engine.isSessionActive() ? engine.getCurrentSessionLabel() : "passive"))
                        .withStyle(ChatFormatting.WHITE)));
        ProbeClientBridge.printChat(Component.literal("  Candidates=" + r.summary.totalCandidates
                + ", Transformed=" + r.summary.transformedMethods
                + ", Invoked=" + r.summary.candidatesInvoked
                + ", PinyinHits=" + r.summary.candidatesWithPinyinDelta)
                .withStyle(ChatFormatting.GRAY));

        int shown = 0;
        for (CandidateRuntimeResult c : r.results) {
            if (c.pinyinDeltaHits > 0 && shown < 5) {
                ProbeClientBridge.printChat(Component.literal("  * #" + c.id + " [" + c.type + "] hits=" + c.pinyinDeltaHits
                        + " " + c.target).withStyle(ChatFormatting.GREEN));
                shown++;
            }
        }
        ProbeClientBridge.printChat(Component.literal("  Commands: /jechprobe start [label] | stop | export | mode <active|observe> | toggle <id> | confirm <yes|no> [note]")
                .withStyle(ChatFormatting.DARK_GRAY));
        return 1;
    }

    private static int startSession(String label) {
        ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
        engine.startSession(label);
        ProbeClientBridge.printChat(Component.literal("[JECh Probe] 开始录制窗口 / Recording started: ")
                .withStyle(ChatFormatting.GREEN)
                .append(Component.literal(engine.getCurrentSessionLabel()).withStyle(ChatFormatting.AQUA)));
        return 1;
    }

    private static int stopSession() {
        ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
        ProbeReport.SessionWindow w = engine.stopSession();
        if (w == null) {
            ProbeClientBridge.printChat(Component.literal("[JECh Probe] 当前没有活动录制窗口 / No active session.")
                    .withStyle(ChatFormatting.YELLOW));
        } else {
            ProbeClientBridge.printChat(Component.literal("[JECh Probe] 录制结束 / Session stopped: " + w.label
                    + " (pinyinHits=" + w.pinyinDeltaHits + ")").withStyle(ChatFormatting.GREEN));
        }
        ProbeClientBridge.exportAndNotify();
        return 1;
    }

    private static int setMode(boolean active) {
        ProbeRuntime.getEngine().setGlobalActiveMode(active);
        ProbeClientBridge.printChat(Component.literal("[JECh Probe] 模式已切换 / Mode set to: "
                + (active ? "active (启用拼音匹配)" : "observe (仅观察不改写结果)"))
                .withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int toggleCandidate(int id) {
        ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
        if (!engine.isCandidatePresent(id)) {
            ProbeClientBridge.printChat(Component.literal("[JECh Probe] 未找到候选 ID #" + id)
                    .withStyle(ChatFormatting.RED));
            return 0;
        }
        boolean enabled = engine.toggleCandidate(id);
        ProbeClientBridge.printChat(Component.literal("[JECh Probe] Candidate #" + id + " -> "
                + (enabled ? "ACTIVE" : "OBSERVE")).withStyle(ChatFormatting.AQUA));
        return 1;
    }

    private static int confirm(boolean worked, String note) {
        ProbeRuntime.getEngine().setUserConfirmation(worked, note);
        ProbeClientBridge.printChat(Component.literal("[JECh Probe] 已记录验证结果 / Recorded confirmation: "
                + (worked ? "YES" : "NO") + (note.isBlank() ? "" : (" (" + note + ")")))
                .withStyle(worked ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        ProbeClientBridge.exportAndNotify();
        return 1;
    }
}
