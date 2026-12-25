package com.saymuc.spotifymod.client;

/** Logical pixel layout shared by every Minecraft frontend (the legacy split player is canonical). */
record PlayerScreenLayout(int width,int height,int split,int playerX,int playerW,int coverSize,
                          int titleY,int progressY,int controlsY,int volumeY,int lyricsY,int lyricsBottom) {
    static final int MARGIN=8, SEARCH_Y=31, TOOLBAR_Y=54, LIST_Y=76, ROW_H=26;
    static PlayerScreenLayout of(int width,int height){
        int split=Math.max(1,Math.min(width-9,Math.max(width/2,Math.min(width*2/3,width-140))));
        int px=split+2,pw=Math.max(1,width-px-MARGIN);
        int cover=Math.max(0,Math.min(Math.min(74,pw-6),height-205));
        int title=37+cover,progress=title+26,controls=progress+18,volume=controls+31;
        int lyrics=volume+24;
        return new PlayerScreenLayout(width,height,split,px,pw,cover,title,progress,controls,volume,lyrics,Math.max(lyrics,height-15));
    }
    int listX(){return MARGIN;}
    int listW(){return Math.max(1,split-MARGIN-5);}
    int tabW(){return Math.min(70,Math.max(1,listW()/2));}
    int playlistPlayX(){return listX()+tabW()+4;}
    int playlistShuffleX(){return playlistPlayX()+28;}
    int playlistShuffleW(){return Math.max(1,listX()+listW()-playlistShuffleX());}
    int listHeight(){return Math.max(1,height-LIST_Y-20);}
    int listRows(){return Math.max(0,listHeight()/ROW_H);}
    int closeX(){return width-MARGIN-22;}
    int settingsW(){return Math.min(92,Math.max(1,(closeX()-MARGIN-8)*2/5));}
    int settingsX(){return closeX()-4-settingsW();}
    int roomsW(){return Math.min(105,Math.max(1,settingsX()-MARGIN-4));}
    int roomsX(){return settingsX()-4-roomsW();}
    int transportX(int index){
        int slot=Math.max(1,(playerW-Math.min(64,Math.max(40,playerW/2)))/3);
        return playerX+index*slot;
    }
    int transportW(int index){int slot=Math.max(1,(playerW-Math.min(64,Math.max(40,playerW/2)))/3);return index==3?Math.max(1,playerW-3*slot):Math.max(1,slot-2);}
    int volumeButtonW(){return Math.max(1,Math.min(24,playerW/4));}
    int volumeLabelX(){return playerX+volumeButtonW()+2;}
    int volumeLabelW(){return Math.max(1,playerW-2*(volumeButtonW()+2));}
}
