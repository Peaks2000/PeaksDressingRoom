// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A file picker inside Minecraft, also usable when the JVM runs in headless mode. */
final class ImportScreen extends Screen {
    private record Row(String title, Runnable open) {}
    private enum View { FILES, PACK, RECENT }
    private final DressingScreen editor;
    private final String owner;
    private final Path home = Path.of(System.getProperty("user.home"));
    private final Path downloads = home.resolve("Downloads");
    private Path directory = Files.isDirectory(downloads) ? downloads : home;
    private View view = View.FILES;
    private List<Row> rows = List.of();
    private String caption = "", error = "";
    private int page, filePage, perPage, left, span, top;

    ImportScreen(DressingScreen editor, String owner) {
        super(Component.literal("Import skin"));
        this.editor = editor;
        this.owner = owner;
    }

    private Button button(int x, int y, int w, String text, Runnable action) {
        String shown = font.width(text) > w - 10 ? font.plainSubstrByWidth(text, w - 19) + "…" : text;
        var builder = Button.builder(Component.literal(shown), b -> action.run()).bounds(x, y, w, 18);
        if (!shown.equals(text)) builder.tooltip(Tooltip.create(Component.literal(text)));
        return addRenderableWidget(builder.build());
    }

    @Override
    protected void init() {
        span = Math.min(width - 16, 410);
        left = (width - span) / 2;
        perPage = Math.clamp((height - 113) / 20, 1, 12);
        top = Math.max(3, (height - 104 - perPage * 20) / 2);
        if (!editor.accountCurrent()) return;
        if (view == View.FILES && caption.isEmpty()) listFiles();
        int quarter = span / 4;
        button(left, top + 16, quarter - 2, "Downloads", () -> browse(downloads)).active = Files.isDirectory(downloads);
        button(left + quarter, top + 16, quarter - 2, "Home", () -> browse(home));
        button(left + quarter * 2, top + 16, quarter - 2, "Game folder",
                () -> browse(FabricLoader.getInstance().getGameDir()));
        button(left + quarter * 3, top + 16, span - quarter * 3, "LAN looks (" + Room.imports(owner).size() + ")",
                this::recent);
        if (view == View.FILES)
            button(left, top + 37, 38, "Up", () -> browse(directory.getParent())).active = directory.getParent() != null;
        int pages = Math.max(1, Math.ceilDiv(rows.size(), perPage));
        page = Math.clamp(page, 0, pages - 1);
        for (int i = 0; i < perPage && page * perPage + i < rows.size(); ++i) {
            Row row = rows.get(page * perPage + i);
            button(left, top + 59 + 20 * i, span, row.title(), row.open());
        }
        int bottom = top + 79 + perPage * 20;
        button(left, bottom, 38, "<", () -> turn(-1)).active = page > 0;
        button(left + 40, bottom, 38, ">", () -> turn(1)).active = page + 1 < pages;
        button(left + span - 80, bottom, 80, view == View.FILES ? "Cancel" : "Back", this::onClose);
    }

    private void turn(int by) {
        page += by;
        error = "";
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy < 0 && (page + 1) * perPage < rows.size()) turn(1);
        else if (dy > 0 && page > 0) turn(-1);
        else return false;
        return true;
    }

    private void browse(Path path) {
        directory = path;
        view = View.FILES;
        page = 0;
        listFiles();
        rebuildWidgets();
    }

    private void listFiles() {
        caption = directory.toString();
        error = "";
        try (var stream = Files.list(directory)) {
            List<Row> folders = new ArrayList<>(), skins = new ArrayList<>();
            stream.filter(p -> !p.getFileName().toString().startsWith(".")).forEach(p -> {
                String label = p.getFileName().toString();
                if (Files.isDirectory(p)) folders.add(new Row(label + "/", () -> browse(p)));
                else if (SkinFiles.accepts(p)) skins.add(new Row(label, () -> openFile(p)));
            });
            var alphabetical = Comparator.comparing(Row::title, String.CASE_INSENSITIVE_ORDER);
            // Keep packs near the top of a busy Downloads folder.
            skins.sort(Comparator.<Row>comparingInt(row -> {
                String name = row.title().toLowerCase(Locale.ROOT);
                if (name.endsWith(".mcpack") || name.endsWith(".zip") && name.contains("skin")) return 0;
                return name.endsWith(".zip") ? 1 : 2;
            }).thenComparing(alphabetical));
            folders.sort(alphabetical);
            skins.addAll(folders);
            rows = skins;
        } catch (IOException | RuntimeException e) {
            rows = List.of();
            error = "Cannot read this folder. Choose another.";
        }
    }

    private void show(View next, String title, List<Row> choices) {
        if (view == View.FILES) filePage = page;
        page = 0;
        view = next;
        caption = title;
        rows = choices;
        error = "";
        rebuildWidgets();
    }

    private void recent() {
        var choices = new ArrayList<Row>();
        for (var look : Room.imports(owner)) {
            String title = (choices.size() + 1) + ". " + look.name() + (look.persona() ? " (Creator)" : "");
            choices.add(new Row(title, () -> load(look::copy)));
        }
        show(View.RECENT, "Characters received this session", choices);
    }

    private void openFile(Path path) {
        try {
            var choices = SkinFiles.choices(path);
            if (choices.size() == 1) {
                load(choices.getFirst().load());
                return;
            }
            var items = new ArrayList<Row>();
            for (var choice : choices)
                items.add(new Row((items.size() + 1) + ". " + choice.name(), () -> load(choice.load())));
            show(View.PACK, path.getFileName().toString(), items);
        } catch (IOException | RuntimeException e) {
            error = "Choose a PNG, wardrobe JSON or pack with skins.json.";
        }
    }

    private void load(SkinFiles.Load selection) {
        if (!editor.accountCurrent()) {
            Room.open(editor.parentScreen());
            return;
        }
        Look look;
        try {
            look = selection.read();
        } catch (IOException | RuntimeException e) {
            error = "Cannot load this skin. Check its texture and geometry.";
            return;
        }
        minecraft.gui.setScreen(editor);
        editor.importLook(look);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.size() == 1) openFile(files.getFirst());
        else error = "Drop one file at a time.";
    }

    @Override
    public void tick() {
        if (!editor.accountCurrent()) Room.open(editor.parentScreen());
    }

    @Override
    public void onClose() {
        if (view == View.FILES) minecraft.gui.setScreen(editor);
        else {
            view = View.FILES;
            page = filePage;
            listFiles();
            rebuildWidgets();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        int center = width / 2;
        g.centeredText(font, view == View.PACK ? "Choose a skin" : "Import skin", center, top + 2, 0xffffffff);
        int offset = view == View.FILES ? 42 : 0;
        String title = font.width(caption) > span - offset
                ? "…" + font.plainSubstrByWidth(caption, span - offset - 10, true) : caption;
        g.centeredText(font, title, center + offset / 2, top + 42, 0xffa6e8e3);
        if (rows.isEmpty()) {
            if (view == View.RECENT) {
                String[] help = {"No matching Bedrock character received.",
                        "Wear it in real Bedrock, host a LAN world and join.",
                        "Join it from Peaks, then return here."};
                for (int i = 0; i < help.length; ++i)
                    g.centeredText(font, help[i], center, top + 68 + i * 14, 0xffffffff);
            } else g.centeredText(font, "No skin files here.", center, top + 68, 0xffffffff);
        }
        int bottom = top + 79 + perPage * 20;
        String hint = switch (view) {
            case FILES -> "Select or drop a .mcpack, .zip, .png or wardrobe .json";
            case PACK -> "Choose a character to edit before saving.";
            case RECENT -> "Only matching LAN and proxy looks appear here.";
        };
        g.centeredText(font, font.plainSubstrByWidth(error.isEmpty() ? hint : error, span),
                center, bottom - 15, error.isEmpty() ? 0xffbdf0c0 : 0xffff9393);
        g.centeredText(font, (page + 1) + " / " + Math.max(1, Math.ceilDiv(rows.size(), perPage)),
                center, bottom + 5, 0xffffffff);
    }
}
