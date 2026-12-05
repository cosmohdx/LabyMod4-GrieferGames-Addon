package de.cosmohdx.griefergames.feature.nickname;

import de.cosmohdx.griefergames.GrieferGames;
import net.labymod.api.client.component.Component;
import net.labymod.api.client.gui.hud.hudwidget.text.TextHudWidget;
import net.labymod.api.client.gui.hud.hudwidget.text.TextHudWidgetConfig;
import net.labymod.api.client.gui.hud.hudwidget.text.TextLine;
import net.labymod.api.client.gui.icon.Icon;
import net.labymod.api.client.resources.ResourceLocation;
import net.labymod.api.util.I18n;

public class NicknameHudWidget extends TextHudWidget<TextHudWidgetConfig> {
  public static final String ID = "gg_nickname";

  private GrieferGames griefergames;
  private TextLine line;

  public NicknameHudWidget(GrieferGames griefergames) {
    super(ID);
    this.griefergames = griefergames;

    bindCategory(griefergames.getHudWidgetCategory());
    setIcon(Icon.texture(ResourceLocation.create(griefergames.namespace(), "textures/hud/nickname.png")));
  }

  @Override
  public void load(TextHudWidgetConfig config) {
    super.load(config);
    line = createLine(griefergames.hudWidgetLabel(ID), Component.translatable(griefergames.namespace()+".hudWidget." + ID + ".defaultValue"));
  }

  @Override
  public void onTick(boolean isEditorContext) {
    if(griefergames.state().getNickname() != null) {
      line.updateAndFlush(griefergames.state().getNickname());
    } else {
      line.updateAndFlush(I18n.translate(griefergames.namespace()+".hudWidget." + ID + ".defaultValue"));
    }
  }

  @Override
  public boolean isVisibleInGame() {
    return griefergames.state().isOnGrieferGames() && griefergames.configuration().enabled().get() && griefergames.state().getNickname() != null;
  }
}
