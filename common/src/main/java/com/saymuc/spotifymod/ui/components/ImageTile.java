package com.saymuc.spotifymod.ui.components;
import com.saymuc.spotifymod.ui.core.UiNode;
import com.saymuc.spotifymod.ui.layout.Rect;
import com.saymuc.spotifymod.ui.render.UiRenderBackend;
import com.saymuc.spotifymod.ui.theme.Theme;
/** Prepared texture only, with a neutral placeholder. */
public final class ImageTile extends UiNode {
    private String image;
    public ImageTile(String image){this.image=image;}
    public void setImage(String value){image=value;}
    @Override protected void draw(UiRenderBackend b,Theme t){
        Rect r=bounds();int n=Math.min(r.width,r.height);
        Rect tile=new Rect(r.x+(r.width-n)/2,r.y+(r.height-n)/2,n,n);
        b.roundedRect(tile,4,t.elevated);if(image!=null&&!image.isEmpty())b.image(image,tile);
    }
}
