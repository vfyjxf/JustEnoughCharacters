package me.towdium.jecharacters.probe.client;

import me.towdium.jecharacters.probe.asm.ProbeTransformLog;
import me.towdium.jecharacters.probe.model.ProbeManifest;
import me.towdium.jecharacters.probe.runtime.JechPinyinMatcher;
import me.towdium.jecharacters.probe.runtime.ProbeRuntime;
import me.towdium.jecharacters.probe.runtime.ProbeRuntimeEngine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Shared Minecraft client lifecycle & UI messaging bridge for NeoForge and Fabric probe harnesses.
 */
public final class ProbeClientBridge {

    public static final String MOD_ID = "jech_probe";
    private static final Logger LOGGER = LogManager.getLogger("JechProbeClient");

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static final AtomicBoolean WELCOME_SENT = new AtomicBoolean(false);
    private static final AtomicBoolean SHUTDOWN_EXPORTED = new AtomicBoolean(false);

    private static volatile Path exportDirectory = Path.of("jech-probe");

    private ProbeClientBridge() {
    }

    public static void init(Path gameDir, Path configDir, String jechVersion) {
        if (!INITIALIZED.compareAndSet(false, true)) {
            return;
        }
        exportDirectory = (gameDir != null ? gameDir : Path.of(".")).resolve("jech-probe");
        ProbeRuntimeEngine engine = ProbeRuntime.initDefault(ProbeClientBridge.class.getClassLoader(), configDir);
        engine.setPinyinMatcher(new JechPinyinMatcher());
        engine.setJechVersion(jechVersion);
        engine.setScreenNameSupplier(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) return "";
            Screen screen = mc.screen;
            return screen == null ? "" : screen.getClass().getName();
        });
        engine.setLanguageCodeSupplier(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.options == null) return "";
            return mc.options.languageCode;
        });

        Runtime.getRuntime().addShutdownHook(new Thread(ProbeClientBridge::exportOnShutdown, "jech-probe-shutdown-export"));
        LOGGER.info("JECh Compat Probe Harness initialized (probeId={}, candidates={}, exportDir={})",
                engine.getManifest().probeId, engine.getManifest().candidates.size(), exportDirectory);
    }

    public static Path getExportDirectory() {
        return exportDirectory;
    }

    public static void printChat(Component component) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null) {
            mc.execute(() -> mc.gui.getChat().addMessage(component));
        }
    }

    public static void sendWelcomeBannerOnce() {
        if (!WELCOME_SENT.compareAndSet(false, true)) {
            return;
        }
        ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
        ProbeManifest m = engine.getManifest();
        int transformedMethods = ProbeTransformLog.getTransformedCandidateIds().size();
        int transformedClasses = ProbeTransformLog.getTransformedClasses().size();

        printChat(Component.literal("[JECh Probe] ")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("已加载自测探针 / Probe Ready: ")
                        .withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(m.probeId + " (" + m.targetMod.name + ")")
                        .withStyle(ChatFormatting.AQUA)));

        printChat(Component.literal("  候选目标 / Candidates: " + m.candidates.size()
                + " (已注入 / Instrumented: " + transformedMethods + " methods in " + transformedClasses + " classes)")
                .withStyle(ChatFormatting.GRAY));

        if (!engine.buildReport().summary.jechDetected) {
            printChat(Component.literal("  [警告/WARN] 未检测到 JustEnoughCharacters (JECh)，请确认 JECh 已安装！")
                    .withStyle(ChatFormatting.RED));
        }

        printChat(Component.literal("  测试步骤: 打开目标模组搜索框输入拼音(如 tie/zuan) -> 确认是否生效 -> 运行 ")
                .withStyle(ChatFormatting.WHITE)
                .append(Component.literal("/jechprobe confirm yes")
                        .withStyle(ChatFormatting.GREEN))
                .append(Component.literal(" 或 ").withStyle(ChatFormatting.WHITE))
                .append(Component.literal("/jechprobe export")
                        .withStyle(ChatFormatting.AQUA))
                .append(Component.literal(" (关闭游戏也会自动导出)").withStyle(ChatFormatting.GRAY)));
    }

    public static void exportAndNotify() {
        ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
        try {
            ProbeRuntimeEngine.ExportedFiles files = engine.exportToDirectory(exportDirectory);
            long deltaCandidates = files.report().summary.candidatesWithPinyinDelta;

            printChat(Component.literal("[JECh Probe] ")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                    .append(Component.literal("报告已导出 / Report Exported! 命中拼音目标数 / Pinyin-matched targets: " + deltaCandidates)
                            .withStyle(deltaCandidates > 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW)));

            MutableComponent mdLink = Component.literal("  [点击打开 Markdown 摘要 (可直接复制粘贴到 GitHub Issue)] ")
                    .withStyle(style -> style
                            .withColor(ChatFormatting.AQUA)
                            .withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, files.markdownFile().toAbsolutePath().toString()))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.literal(files.markdownFile().toAbsolutePath().toString()))));
            printChat(mdLink);

            MutableComponent dirLink = Component.literal("  [点击打开导出文件夹 / Open Folder: " + exportDirectory.toAbsolutePath() + "]")
                    .withStyle(style -> style
                            .withColor(ChatFormatting.GRAY)
                            .withUnderlined(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, exportDirectory.toAbsolutePath().toString())));
            printChat(dirLink);
        } catch (Exception e) {
            LOGGER.error("Failed to export probe report", e);
            printChat(Component.literal("[JECh Probe] 导出失败 / Export failed: " + e.getMessage())
                    .withStyle(ChatFormatting.RED));
        }
    }

    public static void exportOnShutdown() {
        if (!SHUTDOWN_EXPORTED.compareAndSet(false, true)) {
            return;
        }
        try {
            ProbeRuntimeEngine engine = ProbeRuntime.getEngine();
            if (engine.getManifest().candidates.isEmpty()) {
                return;
            }
            engine.exportToDirectory(exportDirectory);
        } catch (Exception e) {
            LOGGER.error("Failed to auto-export probe report on shutdown", e);
        }
    }
}
