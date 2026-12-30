package com.saymuc.spotifymod.client;

import com.saymuc.spotifymod.ui.platform.ForgeUiHost;
import com.saymuc.spotifymod.ui.screens.party.PartyScreen;
import com.saymuc.spotifymod.ui.theme.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.util.ResourceLocation;
import java.util.*;

/** Minecraft host only; the entire Party presentation is shared. */
final class LegacyRoomsScreen extends ForgeUiHost {
    private final PartyUiBinding binding;
    private final PartyScreen view;
    private final Map<String,ResourceLocation> textures=new HashMap<>();
    LegacyRoomsScreen(GuiScreen parent){this(parent,new PartyUiBinding(
        ()->Minecraft.getMinecraft().displayGuiScreen(SharedLegacyPlayerScreen.select(Minecraft.getMinecraft().currentScreen)),
        ()->Minecraft.getMinecraft().displayGuiScreen(parent),uri->{try{java.awt.Desktop.getDesktop().browse(uri);}catch(Exception e){throw new IllegalStateException(e);}}));}
    private LegacyRoomsScreen(GuiScreen parent,PartyUiBinding binding){this(parent,binding,new PartyScreen(binding,binding.state()));}
    private LegacyRoomsScreen(GuiScreen parent,PartyUiBinding binding,PartyScreen view){super(parent,view,Theme.playerMenu(),1);this.binding=binding;this.view=view;}
    void changed(){view.update(binding.state());}
    @Override public void updateScreen(){changed();textures.clear();for(String key:binding.imageKeys()){ResourceLocation id=ForgeCovers.get(key);if(id!=null)textures.put(key,id);}}
    @Override protected Map<String,ResourceLocation> images(){return textures;}
}
