package com.saymuc.spotifymod.ui.navigation;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
/** Bounded navigation history; a back action is never a domain command. */
public final class Navigation<T> {
    private final Deque<T> history=new ArrayDeque<>();
    private final int limit;
    public Navigation(T root,int limit){if(limit<1)throw new IllegalArgumentException();this.limit=limit;history.push(Objects.requireNonNull(root));}
    public T current(){return history.peek();}
    public boolean canBack(){return history.size()>1;}
    public void push(T page){Objects.requireNonNull(page);if(history.size()>=limit)throw new IllegalStateException("navigation limit");history.push(page);}
    public T back(){if(canBack())history.pop();return current();}
}
