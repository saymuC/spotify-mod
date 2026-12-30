package com.saymuc.spotifymod.ui.platform;

import com.mojang.blaze3d.platform.NativeImage;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.core.UiScene;
import com.saymuc.spotifymod.ui.input.UiKey;
import com.saymuc.spotifymod.ui.theme.Theme;
import com.saymuc.spotifymod.ui.typography.SharedFont;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Opt-in host for shared screens; no Party/audio lifecycle calls. */
public class FabricUiHost extends Screen {
    private static final AtomicInteger IDS=new AtomicInteger();
    private final Screen parent;
    private final UiNode root;
    private final Theme theme;
    private final double scale;
    private UiScene scene;
    private com.saymuc.spotifymod.ui.render.FrameProbe probe;
    /** Only test fixtures activate sampling; ordinary rendering does not read the clock. */
    public com.saymuc.spotifymod.ui.render.FrameProbe beginFrameProbe(){
        probe=new com.saymuc.spotifymod.ui.render.FrameProbe();return probe;
    }
    public boolean typing(){return scene!=null&&scene.typing();}
    public UiNode root(){return root;}
    private Identifier atlas;
    private final Set<Integer> held=new HashSet<>();
    public FabricUiHost(Screen parent,UiNode root,Theme theme,double scale){
        super(Component.literal("Spotify UI"));this.parent=parent;this.root=root;this.theme=theme;this.scale=scale;
    }
    @Override protected void init(){
        if(scene==null)scene=new UiScene(root);
        if(atlas==null&&theme!=Theme.CLASSIC_MENU){
            Identifier id=Identifier.fromNamespaceAndPath("spotify_mod","sui/font_"+IDS.incrementAndGet());
            try{
                DynamicTexture texture=new DynamicTexture(()->"SUI glyph atlas",NativeImage.read(SharedFont.png()));
                minecraft.getTextureManager().register(id,texture);atlas=id;
            }catch(IOException ex){throw new IllegalStateException("Cannot decode embedded SUI font",ex);}
        }
        scene.resize(width,height,scale);
    }
    protected java.util.Map<String,Identifier> images(){return Collections.emptyMap();}
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partialTick){
        if(scene==null||atlas==null&&theme!=Theme.CLASSIC_MENU)return;
        long start=probe==null?0:System.nanoTime();
        try{
            if(theme==Theme.CLASSIC_MENU)super.render(g,mouseX,mouseY,partialTick);
            scene.mouseMove(mouseX,mouseY);
            scene.render(new FabricUiBackend(g,atlas,images(),theme==Theme.CLASSIC_MENU),theme);
        }finally{if(probe!=null)probe.record(System.nanoTime()-start);}
    }
    @Override public boolean mouseClicked(MouseButtonEvent e,boolean doubleClick){return scene!=null&&scene.mouseDown(e.x(),e.y(),e.button());}
    @Override public boolean mouseReleased(MouseButtonEvent e){return scene!=null&&scene.mouseUp(e.x(),e.y(),e.button());}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){return scene!=null&&scene.scroll(x,y,vertical);}
    @Override public boolean charTyped(CharacterEvent e){if(scene!=null)scene.textInput(e.codepoint());return true;}
    @Override public boolean keyPressed(KeyEvent e){
        if(scene==null)return true;
        int k=e.key();boolean initial=held.add(k);
        boolean shift=(e.modifiers()&GLFW.GLFW_MOD_SHIFT)!=0;
        boolean control=(e.modifiers()&(GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_SUPER))!=0;
        if(k==GLFW.GLFW_KEY_ESCAPE){if(initial)onClose();return true;}
        if(k==GLFW.GLFW_KEY_TAB){if(initial)scene.tab(shift);return true;}
        if(k==GLFW.GLFW_KEY_ENTER||k==GLFW.GLFW_KEY_KP_ENTER){if(initial)scene.enter();return true;}
        if(control&&k==GLFW.GLFW_KEY_V){if(initial)scene.paste(minecraft.keyboardHandler.getClipboard());return true;}
        if(control&&(k==GLFW.GLFW_KEY_C||k==GLFW.GLFW_KEY_X)){
            if(initial){String selection=scene.selectionForClipboard();if(selection!=null){minecraft.keyboardHandler.setClipboard(selection);if(k==GLFW.GLFW_KEY_X)scene.cutSelection();}}
            return true;
        }
        int mapped=map(k,control);if(mapped!=0)scene.keyInput(mapped,shift,control);
        return true; // no game shortcut fall-through while this screen is open
    }
    @Override public boolean keyReleased(KeyEvent e){held.remove(e.key());return true;}
    private static int map(int k,boolean ctrl){
        switch(k){
            case GLFW.GLFW_KEY_BACKSPACE:return UiKey.BACKSPACE;
            case GLFW.GLFW_KEY_DELETE:return UiKey.DELETE;
            case GLFW.GLFW_KEY_UP:return UiKey.UP;
            case GLFW.GLFW_KEY_DOWN:return UiKey.DOWN;
            case GLFW.GLFW_KEY_LEFT:return UiKey.LEFT;
            case GLFW.GLFW_KEY_RIGHT:return UiKey.RIGHT;
            case GLFW.GLFW_KEY_HOME:return UiKey.HOME;
            case GLFW.GLFW_KEY_END:return UiKey.END;
            case GLFW.GLFW_KEY_A:return ctrl?UiKey.SELECT_ALL:0;
            default:return 0;
        }
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
    @Override public void removed(){
        if(scene!=null){scene.close();scene=null;}
        if(atlas!=null){minecraft.getTextureManager().release(atlas);atlas=null;}
        held.clear();probe=null;super.removed();
    }
    @Override public boolean isPauseScreen(){return false;}
}
