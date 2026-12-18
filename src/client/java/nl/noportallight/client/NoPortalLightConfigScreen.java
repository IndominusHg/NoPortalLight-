package nl.noportallight.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** RGB and HEX configuration screen for NoPortalLight 26.3. */
public final class NoPortalLightConfigScreen extends Screen {
    private final Screen parent;
    private int dragging = -1;
    private double sliderMouseX;
    private EditBox hexField;
    private boolean syncingHexField;

    private static final int SLIDER_WIDTH = 174;
    private static final int ROW_HEIGHT = 19;

    public NoPortalLightConfigScreen(Screen parent) {
        super(Component.literal("NoPortalLight – instellingen"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int center = this.width / 2;
        int left = center - 154;
        int buttonY = this.height - 30;

        addRenderableWidget(Button.builder(
            Component.literal("Standaardkleuren"),
            button -> {
                // EOL ON defaults to red. EOL OFF uses the original vanilla
                // Nether portal texture and is intentionally not recolored.
                NoPortalLightConfig.setActiveColor(255, 0, 0);
                NoPortalLightConfig.setInactiveColor(128, 0, 128);
                syncHexField();
            }
        ).bounds(center - 154, buttonY, 150, 20).build());

        addRenderableWidget(Button.builder(
            Component.literal("Opslaan"),
            button -> {
                NoPortalLightConfig.save();
                onClose();
            }
        ).bounds(center + 4, buttonY, 150, 20).build());

        hexField = new EditBox(
            this.font,
            left + 38,
            129,
            104,
            20,
            Component.literal("HEX-kleur voor EOL AAN")
        );
        hexField.setMaxLength(7);
        hexField.setHint(Component.literal("#FF0000"));
        hexField.setValue(NoPortalLightConfig.activeColorHex());
        hexField.setResponder(value -> {
            if (syncingHexField) return;
            Integer parsed = NoPortalLightConfig.parseHexColor(value);
            if (parsed != null) {
                NoPortalLightConfig.setActiveColor(parsed);
            }
        });
        addRenderableWidget(hexField);

        addRenderableWidget(Button.builder(
            Component.literal("Normale portaal kleur"),
            button -> {
                // Restore the exact vanilla portal texture instead of applying an RGB tint.
                NoPortalLightConfig.useVanillaActiveColor();
                syncHexField();
            }
        ).bounds(left + 148, 129, 160, 20).build());
    }

    @Override
    public void extractRenderState(
        GuiGraphicsExtractor graphics,
        int mouseX,
        int mouseY,
        float partialTick
    ) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        graphics.centeredText(
            this.font,
            this.title,
            this.width / 2,
            18,
            0xFFFFFF
        );

        int left = this.width / 2 - 154;
        drawActiveColorGroup(
            graphics,
            left,
            48,
            "EOL AAN – kleur aanpassen",
            NoPortalLightConfig.activeColorUsesVanilla()
                ? 0x8046A0
                : NoPortalLightConfig.activeColor()
        );

        graphics.text(
            this.font,
            Component.literal("HEX:"),
            left,
            135,
            0xFFFFFF
        );
        graphics.text(
            this.font,
            Component.literal(NoPortalLightConfig.activeColorUsesVanilla()
                ? "EOL AAN – originele Minecraft-portaaltextuur actief"
                : "EOL UIT – originele Minecraft-portaalkleur"),
            left,
            164,
            0xFFFFFF
        );

        graphics.centeredText(
            this.font,
            Component.literal("Vul #RRGGBB in of gebruik de RGB-schuifregelaars."),
            this.width / 2,
            this.height - 48,
            0xB0B0B0
        );
    }

    private void drawActiveColorGroup(
        GuiGraphicsExtractor graphics,
        int left,
        int top,
        String heading,
        int color
    ) {
        graphics.text(
            this.font,
            Component.literal(heading),
            left,
            top,
            0xFFFFFF
        );

        graphics.fill(
            left + 244,
            top - 2,
            left + 308,
            top + 13,
            0xFF000000 | color
        );

        for (int channel = 0; channel < 3; channel++) {
            int rowY = top + 17 + channel * ROW_HEIGHT;
            int value = NoPortalLightConfig.channel(color, channel);
            String label = switch (channel) {
                case 0 -> "R";
                case 1 -> "G";
                default -> "B";
            };

            graphics.text(
                this.font,
                Component.literal(label),
                left,
                rowY + 2,
                0xFFFFFF
            );

            int sliderX = left + 22;
            int sliderY = rowY + 6;
            graphics.fill(
                sliderX,
                sliderY,
                sliderX + SLIDER_WIDTH,
                sliderY + 4,
                0xFF555555
            );

            int knobX = sliderX
                + Math.round((value / 255.0f) * SLIDER_WIDTH);
            graphics.fill(
                knobX - 3,
                sliderY - 3,
                knobX + 4,
                sliderY + 8,
                0xFFFFFFFF
            );

            graphics.text(
                this.font,
                Component.literal(Integer.toString(value)),
                left + 207,
                rowY + 2,
                0xFFFFFF
            );
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 1) {
            double mouseX = event.x();
            double mouseY = event.y();
            int left = this.width / 2 - 154;

            // Only the three visible EOL-ON RGB sliders are draggable.
            for (int channel = 0; channel < 3; channel++) {
                int rowY = 48 + 17 + channel * ROW_HEIGHT;
                int sliderX = left + 22;

                if (mouseX >= sliderX - 4
                    && mouseX <= sliderX + SLIDER_WIDTH + 4
                    && mouseY >= rowY + 1
                    && mouseY <= rowY + 15) {
                    dragging = channel;
                    setDragging(true);
                    sliderMouseX = clampSliderX(mouseX);
                    updateSlider(sliderMouseX);
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(
        MouseButtonEvent event,
        double dragX,
        double dragY
    ) {
        if (dragging >= 0 && event.button() == 1) {
            sliderMouseX = clampSliderX(event.x());
            updateSlider(sliderMouseX);
            return true;
        }

        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 1) {
            dragging = -1;
            sliderMouseX = 0;
            setDragging(false);
        }
        return super.mouseReleased(event);
    }

    private double clampSliderX(double mouseX) {
        int left = this.width / 2 - 154;
        int sliderX = left + 22;
        return Math.max(sliderX, Math.min(sliderX + SLIDER_WIDTH, mouseX));
    }

    private void updateSlider(double mouseX) {
        int channel = dragging;
        int left = this.width / 2 - 154;
        int sliderX = left + 22;
        int value = Math.max(
            0,
            Math.min(
                255,
                (int) Math.round((mouseX - sliderX) / SLIDER_WIDTH * 255.0)
            )
        );

        int color = NoPortalLightConfig.activeColor();
        int red = channel == 0 ? value : NoPortalLightConfig.channel(color, 0);
        int green = channel == 1 ? value : NoPortalLightConfig.channel(color, 1);
        int blue = channel == 2 ? value : NoPortalLightConfig.channel(color, 2);

        NoPortalLightConfig.setActiveColor(red, green, blue);
        syncHexField();
    }

    private void syncHexField() {
        if (hexField == null) return;
        syncingHexField = true;
        try {
            hexField.setValue(NoPortalLightConfig.activeColorHex());
        } finally {
            syncingHexField = false;
        }
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(parent);
    }
}
