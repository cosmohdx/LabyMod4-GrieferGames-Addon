package de.cosmohdx.griefergames.feature.redstone;

import de.cosmohdx.griefergames.GrieferGames;
import net.labymod.api.client.component.Component;
import net.labymod.api.client.gui.hud.hudwidget.text.TextHudWidget;
import net.labymod.api.client.gui.hud.hudwidget.text.TextHudWidgetConfig;
import net.labymod.api.client.gui.hud.hudwidget.text.TextLine;
import net.labymod.api.client.gui.icon.Icon;
import net.labymod.api.client.resources.ResourceLocation;
import net.labymod.api.util.I18n;

public class RedstoneHudWidget extends TextHudWidget<TextHudWidgetConfig> {

  public static final String ID = "gg_redstone";

  private final GrieferGames griefergames;
  private TextLine line;

  public RedstoneHudWidget(GrieferGames griefergames) {
    super(ID);
    this.griefergames = griefergames;

    bindCategory(griefergames.getHudWidgetCategory());
    setIcon(Icon.texture(ResourceLocation.create(griefergames.namespace(), "textures/hud/redstone.png")));
  }

  @Override
  public void load(TextHudWidgetConfig config) {
    super.load(config);
    line = createLine(
        griefergames.hudWidgetLabel(ID),
        Component.translatable(griefergames.namespace() + ".messages.off")
    );
  }

  @Override
  public void onTick(boolean isEditorContext) {
    line.updateAndFlush(griefergames.state().isRedstoneActive()
        ? I18n.translate(griefergames.namespace() + ".messages.on")
        : I18n.translate(griefergames.namespace() + ".messages.off"));
  }

  @Override
  public boolean isVisibleInGame() {
    return griefergames.state().isOnGrieferGames() && griefergames.configuration().enabled().get();
  }
}
