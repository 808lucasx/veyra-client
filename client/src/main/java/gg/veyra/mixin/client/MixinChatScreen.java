package gg.veyra.mixin.client;

//? if > 1.8.9 {
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import gg.veyra.client.emoji.EmojiChatPicker;
import gg.veyra.client.emoji.EmojiRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

//? if >= 26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?}

//? if >= 1.21.10 {
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
//?}

//? if < 26.1 {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}

@Mixin(ChatScreen.class)
public abstract class MixinChatScreen extends Screen {
    @Shadow protected EditBox input;
    @Shadow private CommandSuggestions commandSuggestions;

    protected MixinChatScreen(Component title) {
        super(title);
    }

    @Unique private static final Pattern VEYRA_TOKEN = Pattern.compile("(?<![A-Za-z0-9_:/.+\\-]):([a-z0-9_+\\-]{2,})$");
    @Unique private static final int VEYRA_MAX = 10;
    @Unique private static final int VEYRA_LINE_H = 12;
    @Unique private static final int VEYRA_CHAT_BACKGROUND = 0x80000000;

    @Unique private final EmojiChatPicker veyra$picker = new EmojiChatPicker();

    @Unique private List<String> veyra$suggestions = Collections.emptyList();
    @Unique private int veyra$selected = 0;
    @Unique private int veyra$tokenStart = -1;
    @Unique private String veyra$token = null;
    @Unique private int veyra$dismissedStart = -1;

    @Inject(method = "init", at = @At("TAIL"))
    private void veyra$installEmojiFormatter(CallbackInfo ci) {
        if (input == null) return;
        //? if >= 1.21.10 {
        input.addFormatter((str, offset) -> veyra$formatInput(str));
        //?} else {
        /*input.setFormatter((str, offset) -> veyra$formatInput(str));
        *///?}
    }

    @Unique
    private FormattedCharSequence veyra$formatInput(String str) {
        if (EmojiRegistry.enabled()) {
            FormattedCharSequence styled = EmojiRegistry.styleInput(str, Style.EMPTY);
            if (styled != null) return styled;
        }
        return FormattedCharSequence.forward(str, Style.EMPTY);
    }

    @Unique
    private void veyra$refresh() {
        veyra$suggestions = Collections.emptyList();
        veyra$tokenStart = -1;
        if (input == null || !EmojiRegistry.enabled()) {
            veyra$token = null;
            return;
        }
        if (commandSuggestions != null && commandSuggestions.isVisible()) {
            veyra$token = null;
            return;
        }
        String value = input.getValue();
        int cursor = Math.min(input.getCursorPosition(), value.length());
        Matcher m = VEYRA_TOKEN.matcher(value.substring(0, cursor));
        if (!m.find()) {
            veyra$dismissedStart = -1;
            veyra$token = null;
            return;
        }
        if (m.start() == veyra$dismissedStart) {
            veyra$token = null;
            return;
        }
        veyra$dismissedStart = -1;
        String prefix = m.group(1);
        List<String> found = EmojiRegistry.completions(prefix, VEYRA_MAX);
        if (found.isEmpty()) {
            veyra$token = null;
            return;
        }
        if (!prefix.equals(veyra$token)) {
            veyra$selected = 0;
            veyra$token = prefix;
        }
        veyra$suggestions = found;
        veyra$tokenStart = m.start();
        if (veyra$selected >= found.size()) veyra$selected = 0;
    }

    @Unique
    private boolean veyra$accept() {
        if (veyra$suggestions.isEmpty() || veyra$tokenStart < 0) return false;
        String alias = veyra$suggestions.get(veyra$selected);
        String value = input.getValue();
        int cursor = Math.min(input.getCursorPosition(), value.length());
        String before = value.substring(0, veyra$tokenStart);
        String after = value.substring(cursor);
        String insert = ":" + alias + ":";
        input.setValue(before + insert + after);
        input.setCursorPosition((before + insert).length());
        veyra$suggestions = Collections.emptyList();
        veyra$tokenStart = -1;
        veyra$token = null;
        return true;
    }

    @Unique
    private boolean veyra$handleKey(int key, boolean shiftDown) {
        if (veyra$picker.handleKey(key, shiftDown, this::veyra$insertEmoji)) return true;
        if (veyra$suggestions.isEmpty()) return false;
        int n = veyra$suggestions.size();
        switch (key) {
            case InputConstants.KEY_UP:
                veyra$selected = (veyra$selected - 1 + n) % n;
                return true;
            case InputConstants.KEY_DOWN:
                veyra$selected = (veyra$selected + 1) % n;
                return true;
            case InputConstants.KEY_TAB:
            case InputConstants.KEY_RETURN:
            case InputConstants.KEY_NUMPADENTER:
                return veyra$accept();
            case InputConstants.KEY_ESCAPE:
                veyra$dismissedStart = veyra$tokenStart;
                veyra$suggestions = Collections.emptyList();
                veyra$tokenStart = -1;
                veyra$token = null;
                return true;
            default:
                return false;
        }
    }

    @Inject(
        //? if >= 26.4 {
        /*method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V",
        *///?} elif >= 26.1 {
        method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
        //?} else {
        /*method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
        *///?}
        at = @At("TAIL")
    )
    private void veyra$renderEmoji(
        //? if >= 26.1 {
        GuiGraphicsExtractor graphics,
        //?} else {
        /*GuiGraphics graphics,
        *///?}
        //? if < 26.4
        int mouseX, int mouseY, float delta,
        CallbackInfo ci
    ) {
        // Vanilla draws chat lines in this same stratum, and text renders after all fills in a stratum,
        // so without this the chat text shows on top of the picker panel and suggestion list.
        //? if >= 1.21.6
        graphics.nextStratum();
        Font font = Minecraft.getInstance().font;
        if (input != null && EmojiRegistry.enabled()) {
            veyra$picker.layout(input.getX(), input.getY(), input.getWidth());
            //? if >= 26.4 {
            /*veyra$picker.render(graphics, font, graphics.mouseX(), graphics.mouseY());
            *///?} else
            veyra$picker.render(graphics, font, mouseX, mouseY);
        }
        veyra$refresh();
        if (veyra$suggestions.isEmpty() || veyra$picker.isOpen()) return;
        int x = input.getX();
        int bottom = input.getY() - 2;
        int top = bottom - veyra$suggestions.size() * VEYRA_LINE_H;
        int width = 0;
        for (String a : veyra$suggestions) width = Math.max(width, font.width(EmojiRegistry.suggestionRow(a)));
        width += 6;
        graphics.fill(x, top, x + width, bottom, Minecraft.getInstance().options.getBackgroundColor(VEYRA_CHAT_BACKGROUND));
        for (int i = 0; i < veyra$suggestions.size(); i++) {
            int rowY = top + i * VEYRA_LINE_H;
            if (i == veyra$selected) graphics.fill(x, rowY, x + width, rowY + VEYRA_LINE_H, 0x40FFFFFF);
            int color = i == veyra$selected ? 0xFFFFFF00 : 0xFFAAAAAA;
            //? if >= 26.1 {
            graphics.text(font, EmojiRegistry.suggestionRow(veyra$suggestions.get(i)), x + 3, rowY + 2, color);
            //?} else {
            /*graphics.drawString(font, EmojiRegistry.suggestionRow(veyra$suggestions.get(i)), x + 3, rowY + 2, color);
            *///?}
        }
    }

    //? if >= 1.21.10 {
    @Override
    public boolean charTyped(CharacterEvent event) {
        return veyra$picker.charTyped(event.codepoint()) || super.charTyped(event);
    }
    //?} else {
    /*@Override
    public boolean charTyped(char codepoint, int modifiers) {
        return veyra$picker.charTyped(codepoint) || super.charTyped(codepoint, modifiers);
    }
    *///?}

    @WrapMethod(
        //? if >= 1.21.10 {
        method = "keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"
        //?} else {
        /*method = "keyPressed(III)Z"
        *///?}
    )
    //? if >= 1.21.10 {
    private boolean veyra$keyPressed(KeyEvent event, Operation<Boolean> original) {
        return veyra$handleKey(event.key(), event.hasShiftDown()) || original.call(event);
    }
    //?} else {
    /*private boolean veyra$keyPressed(int key, int scan, int mods, Operation<Boolean> original) {
        return veyra$handleKey(key, Screen.hasShiftDown()) || original.call(key, scan, mods);
    }
    *///?}

    @Unique
    private boolean veyra$emojiClicked(double mouseX, double mouseY, int button, boolean shiftDown) {
        if (input == null || !EmojiRegistry.enabled()) return false;
        veyra$picker.layout(input.getX(), input.getY(), input.getWidth());
        return veyra$picker.mouseClicked(mouseX, mouseY, button, shiftDown, this::veyra$insertEmoji);
    }

    @Unique
    private boolean veyra$emojiScrolled(double mouseX, double mouseY, double deltaY) {
        if (input == null || !EmojiRegistry.enabled()) return false;
        veyra$picker.layout(input.getX(), input.getY(), input.getWidth());
        return veyra$picker.mouseScrolled(mouseX, mouseY, deltaY);
    }

    @Unique
    private void veyra$insertEmoji(String alias) {
        String value = input.getValue();
        int cursor = Math.min(input.getCursorPosition(), value.length());
        String insert = ":" + alias + ":";
        input.setValue(value.substring(0, cursor) + insert + value.substring(cursor));
        input.setCursorPosition(cursor + insert.length());
    }

    @WrapMethod(
        //? if >= 1.21.10 {
        method = "mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"
        //?} else {
        /*method = "mouseClicked(DDI)Z"
        *///?}
    )
    //? if >= 1.21.10 {
    private boolean veyra$mouseClicked(MouseButtonEvent event, boolean doubleClick, Operation<Boolean> original) {
        if (veyra$emojiClicked(event.x(), event.y(), event.button(), event.hasShiftDown())) return true;
        return original.call(event, doubleClick);
    }
    //?} else {
    /*private boolean veyra$mouseClicked(double mouseX, double mouseY, int button, Operation<Boolean> original) {
        if (veyra$emojiClicked(mouseX, mouseY, button, Screen.hasShiftDown())) return true;
        return original.call(mouseX, mouseY, button);
    }
    *///?}

    @WrapMethod(method = "mouseScrolled(DDDD)Z")
    private boolean veyra$mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY, Operation<Boolean> original) {
        if (veyra$emojiScrolled(mouseX, mouseY, deltaY)) return true;
        return original.call(mouseX, mouseY, deltaX, deltaY);
    }
}
//?} else {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.gui.screen.game.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.render.TextRenderer;
import org.lwjgl.input.Mouse;
import com.mojang.blaze3d.platform.InputConstants;
import org.polyfrost.oneconfig.internal.legacy.KeyCodes;
import gg.veyra.client.emoji.EmojiChatPicker;
import gg.veyra.client.emoji.EmojiRegistry;
import gg.veyra.client.emoji.PickerGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Mixin(ChatScreen.class)
public abstract class MixinChatScreen extends Screen {
    @Shadow protected TextFieldWidget chatField;

    @Unique private static final Pattern VEYRA_TOKEN = Pattern.compile("(?<![A-Za-z0-9_:/.+\\-]):([a-z0-9_+\\-]{2,})$");
    @Unique private static final int VEYRA_MAX = 10;
    @Unique private static final int VEYRA_LINE_H = 12;
    @Unique private static final int VEYRA_CHAT_BACKGROUND = 0x80000000;

    @Unique private final EmojiChatPicker veyra$picker = new EmojiChatPicker();

    @Unique private List<String> veyra$suggestions = Collections.emptyList();
    @Unique private int veyra$selected = 0;
    @Unique private int veyra$tokenStart = -1;
    @Unique private String veyra$token = null;
    @Unique private int veyra$dismissedStart = -1;

    @Unique
    private void veyra$layout() {
        veyra$picker.layout(chatField.x, chatField.y, chatField.getInnerWidth());
    }

    @Unique
    private void veyra$refresh() {
        veyra$suggestions = Collections.emptyList();
        veyra$tokenStart = -1;
        if (chatField == null || !EmojiRegistry.enabled()) {
            veyra$token = null;
            return;
        }
        String value = chatField.getText();
        int cursor = Math.min(chatField.getCursor(), value.length());
        Matcher m = VEYRA_TOKEN.matcher(value.substring(0, cursor));
        if (!m.find()) {
            veyra$dismissedStart = -1;
            veyra$token = null;
            return;
        }
        if (m.start() == veyra$dismissedStart) {
            veyra$token = null;
            return;
        }
        veyra$dismissedStart = -1;
        String prefix = m.group(1);
        List<String> found = EmojiRegistry.completions(prefix, VEYRA_MAX);
        if (found.isEmpty()) {
            veyra$token = null;
            return;
        }
        if (!prefix.equals(veyra$token)) {
            veyra$selected = 0;
            veyra$token = prefix;
        }
        veyra$suggestions = found;
        veyra$tokenStart = m.start();
        if (veyra$selected >= found.size()) veyra$selected = 0;
    }

    @Unique
    private boolean veyra$accept() {
        if (veyra$suggestions.isEmpty() || veyra$tokenStart < 0) return false;
        String alias = veyra$suggestions.get(veyra$selected);
        String value = chatField.getText();
        int cursor = Math.min(chatField.getCursor(), value.length());
        String before = value.substring(0, veyra$tokenStart);
        String after = value.substring(cursor);
        String insert = ":" + alias + ":";
        chatField.setText(before + insert + after);
        chatField.setCursor((before + insert).length());
        veyra$suggestions = Collections.emptyList();
        veyra$tokenStart = -1;
        veyra$token = null;
        return true;
    }

    @Unique
    private boolean veyra$handleKey(int key, boolean shiftDown) {
        if (veyra$picker.handleKey(key, shiftDown, this::veyra$insertEmoji)) return true;
        if (veyra$suggestions.isEmpty()) return false;
        int n = veyra$suggestions.size();
        switch (key) {
            case InputConstants.KEY_UP:
                veyra$selected = (veyra$selected - 1 + n) % n;
                return true;
            case InputConstants.KEY_DOWN:
                veyra$selected = (veyra$selected + 1) % n;
                return true;
            case InputConstants.KEY_TAB:
            case InputConstants.KEY_RETURN:
            case InputConstants.KEY_NUMPADENTER:
                return veyra$accept();
            case InputConstants.KEY_ESCAPE:
                veyra$dismissedStart = veyra$tokenStart;
                veyra$suggestions = Collections.emptyList();
                veyra$tokenStart = -1;
                veyra$token = null;
                return true;
            default:
                return false;
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void veyra$renderEmoji(int mouseX, int mouseY, float delta, CallbackInfo ci) {
        TextRenderer font = Minecraft.getInstance().textRenderer;
        if (chatField != null && EmojiRegistry.enabled()) {
            veyra$layout();
            veyra$picker.render(PickerGraphics.INSTANCE, font, mouseX, mouseY);
        }
        veyra$refresh();
        if (veyra$suggestions.isEmpty() || veyra$picker.isOpen()) return;
        int x = chatField.x;
        int bottom = chatField.y - 2;
        int top = bottom - veyra$suggestions.size() * VEYRA_LINE_H;
        int width = 0;
        for (String a : veyra$suggestions) width = Math.max(width, font.getWidth(EmojiRegistry.suggestionText(a)));
        width += 6;
        GuiElement.fill(x, top, x + width, bottom, VEYRA_CHAT_BACKGROUND);
        for (int i = 0; i < veyra$suggestions.size(); i++) {
            int rowY = top + i * VEYRA_LINE_H;
            if (i == veyra$selected) GuiElement.fill(x, rowY, x + width, rowY + VEYRA_LINE_H, 0x40FFFFFF);
            int color = i == veyra$selected ? 0xFFFFFF00 : 0xFFAAAAAA;
            font.drawWithShadow(EmojiRegistry.suggestionText(veyra$suggestions.get(i)), x + 3, rowY + 2, color);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void veyra$keyPressed(char chr, int key, CallbackInfo ci) {
        if (veyra$handleKey(KeyCodes.fromLegacy(key).getValue(), Screen.isShiftDown())
                || (chr >= ' ' && veyra$picker.charTyped(chr))) {
            ci.cancel();
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void veyra$mouseClicked(int mouseX, int mouseY, int button, CallbackInfo ci) {
        if (chatField == null || !EmojiRegistry.enabled()) return;
        veyra$layout();
        if (veyra$picker.mouseClicked(mouseX, mouseY, KeyCodes.mouseFromLegacy(button), Screen.isShiftDown(), this::veyra$insertEmoji)) ci.cancel();
    }

    @Inject(method = "handleMouse", at = @At("HEAD"), cancellable = true)
    private void veyra$mouseScrolled(CallbackInfo ci) {
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0 || chatField == null || !EmojiRegistry.enabled()) return;
        int mouseX = Mouse.getEventX() * this.width / this.minecraft.width;
        int mouseY = this.height - Mouse.getEventY() * this.height / this.minecraft.height - 1;
        veyra$layout();
        if (veyra$picker.mouseScrolled(mouseX, mouseY, wheel)) ci.cancel();
    }

    @Unique
    private void veyra$insertEmoji(String alias) {
        String value = chatField.getText();
        int cursor = Math.min(chatField.getCursor(), value.length());
        String insert = ":" + alias + ":";
        chatField.setText(value.substring(0, cursor) + insert + value.substring(cursor));
        chatField.setCursor(cursor + insert.length());
    }
}
*///?}
