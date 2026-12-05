package de.cosmohdx.griefergames.feature.subserver;

import de.cosmohdx.griefergames.GrieferGames;
import net.labymod.api.client.gui.hud.hudwidget.text.TextHudWidget;
import net.labymod.api.client.gui.hud.hudwidget.text.TextHudWidgetConfig;
import net.labymod.api.client.gui.hud.hudwidget.text.TextLine;
import net.labymod.api.client.gui.icon.Icon;
import net.labymod.api.client.resources.ResourceLocation;

public class SubServerHUDWidget extends TextHudWidget<TextHudWidgetConfig> {
  public static final String ID = "gg_subserver";

  private GrieferGames griefergames;
  private TextLine line;

  public SubServerHUDWidget(GrieferGames griefergames) {
    super(ID);
    this.griefergames = griefergames;

    bindCategory(griefergames.getHudWidgetCategory());
    setIcon(Icon.texture(ResourceLocation.create(griefergames.namespace(), "textures/hud/subserver.png")));
  }

  //if CB .toUpperCase
  //if other helper.capitalize

  @Override
  public void load(TextHudWidgetConfig config) {
    super.load(config);
    line = createLine(
        griefergames.hudWidgetLabel(ID),
        displayValue());
  }

  @Override
  public void onTick(boolean isEditorContext) {
    line.updateAndFlush(isEditorContext ? "Nature" : displayValue());
  }

  private String displayValue() {
    return griefergames.state().getSubServer().isBlank() ? "…" : capitalizedSubserver();
  }

  @Override
  public boolean isVisibleInGame() {
    return griefergames.state().isOnGrieferGames() && griefergames.configuration().enabled().get();
  }

  private String capitalizedSubserver() {
    String subserver = griefergames.state().getSubServer();
    if (subserver.startsWith("cb")) return subserver.toUpperCase();
    return griefergames.helper().capitalize(subserver);
  }
}
