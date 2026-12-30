package com.saymuc.spotifymod.ui.platform;

import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.core.UiScene;
import com.saymuc.spotifymod.ui.input.UiKey;
import com.saymuc.spotifymod.ui.theme.Theme;
import com.saymuc.spotifymod.ui.typography.SharedFont;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Collections;

/** Legacy host with the same logical scene and lifecycle as Fabric. */
public class ForgeUiHost extends GuiScreen {
    private final GuiScreen parent;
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
    private ResourceLocation atlas;
    private char highSurrogate;
    public ForgeUiHost(GuiScreen parent,UiNode root,Theme theme,double scale){
        this.parent=parent;this.root=root;this.theme=theme;this.scale=scale;
    }
    @Override public void initGui(){
        if(scene==null)scene=new UiScene(root);
        if(atlas==null&&theme!=Theme.CLASSIC_MENU)try{
            atlas=mc.getTextureManager().getDynamicTextureLocation("sui_font",new DynamicTexture(ImageIO.read(new ByteArrayInputStream(SharedFont.png()))));
        }catch(IOException ex){throw new IllegalStateException("Cannot decode embedded SUI font",ex);}
        Keyboard.enableRepeatEvents(true);
        scene.resize(width,height,scale);
    }
    protected java.util.Map<String,ResourceLocation> images(){return Collections.emptyMap();}
    @Override public void drawScreen(int x,int y,float partialTicks){
        if(scene==null||atlas==null&&theme!=Theme.CLASSIC_MENU)return;
        long start=probe==null?0:System.nanoTime();
        try{
            if(theme==Theme.CLASSIC_MENU)drawDefaultBackground();
            scene.mouseMove(x,y);
            try(ForgeUiBackend backend=new ForgeUiBackend(mc,atlas,images(),theme==Theme.CLASSIC_MENU)){scene.render(backend,theme);}
        }finally{if(probe!=null)probe.record(System.nanoTime()-start);}
    }
    @Override protected void mouseClicked(int x,int y,int b){if(scene!=null)scene.mouseDown(x,y,b);}
    @Override protected void mouseReleased(int x,int y,int b){if(scene!=null)scene.mouseUp(x,y,b);}
    @Override public void handleMouseInput()throws IOException{
        super.handleMouseInput();
        int wheel=Mouse.getEventDWheel();
        if(wheel!=0&&scene!=null){
            int x=Mouse.getEventX()*width/mc.displayWidth,y=height-Mouse.getEventY()*height/mc.displayHeight-1;
            scene.scroll(x,y,wheel/120.0);
        }
    }
    @Override protected void keyTyped(char c,int key){
        if(scene==null)return;
        boolean repeat=Keyboard.isRepeatEvent();
        if(key==Keyboard.KEY_ESCAPE){if(!repeat)mc.displayGuiScreen(parent);return;}
        if(key==Keyboard.KEY_TAB){if(!repeat)scene.tab(isShiftKeyDown());return;}
        if(key==Keyboard.KEY_RETURN||key==Keyboard.KEY_NUMPADENTER){if(!repeat)scene.enter();return;}
        if(isCtrlKeyDown()&&key==Keyboard.KEY_V){if(!repeat)scene.paste(getClipboardString());return;}
        if(isCtrlKeyDown()&&(key==Keyboard.KEY_C||key==Keyboard.KEY_X)){
            if(!repeat){String selection=scene.selectionForClipboard();if(selection!=null){setClipboardString(selection);if(key==Keyboard.KEY_X)scene.cutSelection();}}
            return;
        }
        int mapped=map(key,isCtrlKeyDown());
        if(mapped!=0){scene.keyInput(mapped,isShiftKeyDown(),isCtrlKeyDown());return;}
        if(Character.isHighSurrogate(c)){highSurrogate=c;return;}
        if(Character.isLowSurrogate(c)&&highSurrogate!=0){scene.textInput(Character.toCodePoint(highSurrogate,c));highSurrogate=0;return;}
        highSurrogate=0;if(!Character.isISOControl(c))scene.textInput(c);
    }
    private static int map(int key,boolean ctrl){
        switch(key){
            case Keyboard.KEY_BACK:return UiKey.BACKSPACE;
            case Keyboard.KEY_DELETE:return UiKey.DELETE;
            case Keyboard.KEY_UP:return UiKey.UP;
            case Keyboard.KEY_DOWN:return UiKey.DOWN;
            case Keyboard.KEY_LEFT:return UiKey.LEFT;
            case Keyboard.KEY_RIGHT:return UiKey.RIGHT;
            case Keyboard.KEY_HOME:return UiKey.HOME;
            case Keyboard.KEY_END:return UiKey.END;
            case Keyboard.KEY_A:return ctrl?UiKey.SELECT_ALL:0;
            default:return 0;
        }
    }
    @Override public void onGuiClosed(){
        if(scene!=null){scene.close();scene=null;}
        if(atlas!=null){mc.getTextureManager().deleteTexture(atlas);atlas=null;}
        highSurrogate=0;probe=null;Keyboard.enableRepeatEvents(false);
    }
    @Override public boolean doesGuiPauseGame(){return false;}
}
