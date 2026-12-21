// SPDX-License-Identifier: GPL-3.0-or-later
package dev.peaks.room;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class LibraryScreen extends Screen {
    private record Sync(BedrockLibrary.Snapshot snapshot, List<Look> local, String starter) {}

    private final DressingScreen editor;
    private final Account.Link account;
    private Sync synced;
    private boolean loading, started, owned;
    private int page, perPage, left, span, top;
    private String search = "";
    private String failure = "";
    private BedrockLibrary.Item selected;

    LibraryScreen(DressingScreen editor, Account.Link account) {
        super(Component.literal("Bedrock Library"));
        this.editor = editor;
        this.account = account;
    }

    @Override
    protected void init() {
        span = Math.min(width - 20, 480);
        left = (width - span) / 2;
        perPage = Math.clamp((height - 146) / 22, 1, 10);
        top = Math.max(5, (height - 133 - perPage * 22) / 2);
        int half = span / 2;
        button(left, top + 31, half - 2, "Current Bedrock look", "Look currently equipped on your Bedrock account.",
                () -> selectTab(false)).active = owned;
        button(left + half, top + 31, span - half, "Owned cosmetics", "Cosmetics returned by your Bedrock inventory.",
                () -> selectTab(true)).active = !owned;
        int footer = top + 104 + perPage * 22;
        button(left, footer, 84, loading ? "Syncing…" : "Sync Library", "Refresh the active outfit and owned inventory.",
                this::sync).active = !loading;
        button(left + span - 72, footer, 72, "To editor", "Keep editing the current slot.", this::onClose);
        if (!started) {
            started = true;
            sync();
            return;
        }
        if (owned) initInventory(footer);
        else initCurrentLook();
    }

    private void selectTab(boolean inventory) {
        owned = inventory;
        selected = null;
        page = 0;
        rebuildWidgets();
    }

    private void initCurrentLook() {
        var match = currentLook();
        if (match != null) {
            button(left, top + 80, span, "Edit " + match.name(), "Load the matching outfit into the current local slot.",
                    () -> edit(match, "Bedrock active outfit"));
        } else if (synced != null && synced.starter() != null) {
            button(left, top + 80, span, "Edit " + synced.starter(), "Load the matching Minecraft base appearance.",
                    () -> {
                        minecraft.gui.setScreen(editor);
                        editor.importBase(synced.starter());
                    });
        } else {
            button(left, top + 80, span, "Import a skin or LAN look", "Open the file and linked Bedrock appearance picker.",
                    () -> editor.openImport());
        }
    }

    private List<BedrockLibrary.Item> results() {
        if (synced == null) return List.of();
        String query = search.strip().toLowerCase(Locale.ROOT);
        return synced.snapshot().items().stream().filter(item ->
                (item.title() + " " + item.kind()).toLowerCase(Locale.ROOT).contains(query)).toList();
    }

    private void initInventory(int footer) {
        var field = addRenderableWidget(new EditBox(font, left, top + 55, span, 18, Component.literal("Search cosmetics")));
        field.setHint(Component.literal("Search owned cosmetics"));
        field.setValue(search);
        field.setResponder(value -> {
            if (value.equals(search)) return;
            search = value;
            page = 0;
            selected = null;
            // Preserve keyboard focus while refreshing the filtered results.
            int cursor = field.getCursorPosition();
            rebuildWidgets();
            children().stream().filter(EditBox.class::isInstance).findFirst().ifPresent(widget -> {
                setFocused(widget);
                ((EditBox) widget).moveCursorTo(cursor, false);
            });
        });
        var results = results();
        int pages = Math.max(1, Math.ceilDiv(results.size(), perPage));
        page = Math.clamp(page, 0, pages - 1);
        for (int i = 0; i < perPage && page * perPage + i < results.size(); ++i) {
            var item = results.get(page * perPage + i);
            var label = (item.equals(selected) ? "✓ " : "") + item.title() + "  ·  " + item.kind();
            button(left, top + 78 + i * 22, span, label, item.title(), () -> {
                selected = item;
                rebuildWidgets();
            });
        }
        button(left + 88, footer, 20, "‹", "Previous page", () -> changePage(-1)).active = page > 0;
        button(left + 110, footer, 20, "›", "Next page", () -> changePage(1)).active = page + 1 < pages;
        var match = matchedItem();
        button(left + 134, footer, Math.max(42, span - 208), "Edit matching outfit",
                "Opens a local outfit that contains this owned cosmetic.",
                () -> { if (match != null) edit(match, "Owned Bedrock cosmetic"); }).active = match != null;
    }

    private void changePage(int delta) {
        page += delta;
        selected = null;
        rebuildWidgets();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (!owned || dy == 0) return super.mouseScrolled(x, y, dx, dy);
        int pages = Math.max(1, Math.ceilDiv(results().size(), perPage));
        int next = Math.clamp(page + (dy > 0 ? -1 : 1), 0, pages - 1);
        if (next == page) return false;
        changePage(next - page);
        return true;
    }

    private Look currentLook() {
        if (synced == null || synced.snapshot().active() == null) return null;
        return synced.local().stream().filter(look -> Account.matches(synced.snapshot().active(), look)).findFirst().orElse(null);
    }

    private Look matchedItem() {
        return selected == null || synced == null ? null
                : synced.local().stream().filter(selected::matches).findFirst().orElse(null);
    }

    private void edit(Look look, String source) {
        if (!account.current()) {
            Room.open(editor.parentScreen());
            return;
        }
        minecraft.gui.setScreen(editor);
        editor.importLook(look.copy(), source);
    }

    private Button button(int x, int y, int width, String label, String help, Runnable action) {
        String shown = fit(label, width - 10);
        return addRenderableWidget(Button.builder(Component.literal(shown), ignored -> action.run())
                .bounds(x, y, width, 18).tooltip(Tooltip.create(Component.literal(help))).build());
    }

    private String fit(String label, int width) {
        return font.width(label) <= width ? label : font.plainSubstrByWidth(label, Math.max(0, width - 8)) + "…";
    }

    private void sync() {
        if (loading || !account.current()) return;
        loading = true;
        failure = "";
        var known = Room.imports(account.owner());
        var locale = minecraft.options.languageCode;
        rebuildWidgets();
        CompletableFuture.supplyAsync(() -> {
            try {
                var snapshot = BedrockLibrary.read(account, locale);
                var local = new ArrayList<>(known);
                for (int i = 0; i < Wardrobe.SLOTS; i++) {
                    try {
                        var saved = Account.wardrobe(account.owner()).read(i);
                        if (saved != null) local.add(saved);
                    } catch (java.io.IOException ignored) {
                        // One unreadable slot must not break account sync.
                    }
                }
                String starter = null;
                if (snapshot.active() != null) {
                    try {
                        starter = Account.cast(snapshot.active());
                    } catch (Exception ignored) {
                        // The optional default-cast mappings may not be installed.
                    }
                }
                return new Sync(snapshot, List.copyOf(local), starter);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new java.util.concurrent.CompletionException(exception);
            }
        }).whenComplete((result, error) -> minecraft.execute(() -> {
            loading = false;
            if (minecraft.gui.screen() != this || !account.current()) return;
            if (error == null) synced = result;
            else failure = "Bedrock sync failed. Try Sync Library again.";
            page = 0;
            rebuildWidgets();
        }));
    }

    @Override
    public void tick() {
        if (!account.current()) Room.open(editor.parentScreen());
    }

    @Override
    public void onClose() {
        if (account.current()) minecraft.gui.setScreen(editor);
        else Room.open(editor.parentScreen());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        g.centeredText(font, title, width / 2, top + 3, 0xffffffff);
        g.centeredText(font, fit("Bedrock account  " + account.displayName(), span), width / 2, top + 17, 0xffa6c3d7);
        String status;
        if (loading) status = "Reading the active outfit and owned inventory…";
        else if (!failure.isEmpty()) status = failure;
        else if (!owned) {
            if (synced == null) status = "Sync with your Bedrock account.";
            else if (currentLook() != null || synced.starter() != null) status = "This outfit can be loaded into the current slot.";
            else if (synced.snapshot().active() == null) status = synced.snapshot().appearanceStatus();
            else status = "Outfit found. Import its appearance from Bedrock LAN or a skin file.";
        } else if (selected != null) {
            status = matchedItem() == null ? "Owned. Equip it in Bedrock, then import the outfit over LAN."
                    : "A local outfit contains this cosmetic.";
        } else if (synced != null && !synced.snapshot().inventoryStatus().isEmpty()) {
            status = synced.snapshot().inventoryStatus();
        } else {
            int count = results().size();
            status = count == 0 ? "No cosmetics match this search."
                    : count + " cosmetics  ·  Page " + (page + 1) + " / " + Math.ceilDiv(count, perPage);
        }
        int y = owned ? top + 85 + perPage * 22 : top + 61;
        g.centeredText(font, fit(status, span), width / 2, y, 0xffd3e4f0);
    }
}
