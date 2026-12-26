package com.saymuc.spotifymod.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Small shared UI toolkit for native 1.8.9 screens. */
abstract class LegacyScreen extends GuiScreen {
    final GuiScreen parent;
    private final Map<Integer,Runnable> handlers=new HashMap<>();
    final List<GuiTextField> fields=new ArrayList<>();
    String message="";
    LegacyScreen(GuiScreen parent){this.parent=parent;}
    @Override public void initGui(){buttonList.clear();handlers.clear();fields.clear();Keyboard.enableRepeatEvents(true);build();}
    abstract void build();
    GuiButton button(String label,int x,int y,int w,Runnable action){
        int id=handlers.size()+1;handlers.put(id,action);
        GuiButton b=new GuiButton(id,x,y,w,20,label);buttonList.add(b);return b;
    }
    GuiTextField field(String text,int x,int y,int w,int max){
        GuiTextField f=new GuiTextField(1000+fields.size(),fontRendererObj,x,y,w,20);
        f.setMaxStringLength(max);f.setText(text);fields.add(f);return f;
    }
    void back(){mc.displayGuiScreen(parent);}
    boolean typing(){return fields.stream().anyMatch(GuiTextField::isFocused);}
    void refresh(){initGui();}
    @Override protected void actionPerformed(GuiButton b){Runnable r=handlers.get(b.id);if(r!=null)r.run();}
    @Override protected void mouseClicked(int x,int y,int button)throws IOException{
        for(GuiTextField f:fields)f.mouseClicked(x,y,button);
        super.mouseClicked(x,y,button);
    }
    @Override protected void keyTyped(char c,int key)throws IOException{
        if(key==Keyboard.KEY_ESCAPE){back();return;}
        for(GuiTextField f:fields)if(f.textboxKeyTyped(c,key))return;
        super.keyTyped(c,key);
    }
    @Override public void updateScreen(){for(GuiTextField f:fields)f.updateCursorCounter();}
    @Override public void onGuiClosed(){Keyboard.enableRepeatEvents(false);}
    @Override public boolean doesGuiPauseGame(){return false;}
    @Override public void drawScreen(int x,int y,float delta){
        drawDefaultBackground();drawContent(x,y,delta);
        super.drawScreen(x,y,delta);for(GuiTextField f:fields)f.drawTextBox();
        if(!message.isEmpty())drawCenteredString(fontRendererObj,fontRendererObj.trimStringToWidth(message,width-12),width/2,height-12,0xFFBFD6E6);
    }
    abstract void drawContent(int x,int y,float delta);
    void heading(String s){drawCenteredString(fontRendererObj,s,width/2,8,0xFF65D6A4);}
    void label(String s,int x,int y,int w,int color){fontRendererObj.drawString(DisplayText.fit(s,Math.max(1,w),fontRendererObj::getStringWidth),x,y,color);}
}
