package com.my3dstudio.core;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Bounded Undo/Redo command history stack for non-destructive mobile editing.
 */
public final class HistoryManager {
    public interface Command {
        String getLabel();
        void execute();
        void undo();
    }

    private static final int MAX_HISTORY = 60;

    private final Deque<Command> undoStack = new ArrayDeque<>();
    private final Deque<Command> redoStack = new ArrayDeque<>();

    public void execute(Command cmd) {
        cmd.execute();
        pushExecuted(cmd);
    }

    /**
     * Records a command whose action was already applied interactively (e.g. gizmo drag end).
     */
    public void pushExecuted(Command cmd) {
        undoStack.push(cmd);
        redoStack.clear();
        while (undoStack.size() > MAX_HISTORY) {
            undoStack.removeLast();
        }
    }

    public boolean undo() {
        if (undoStack.isEmpty()) return false;
        Command cmd = undoStack.pop();
        cmd.undo();
        redoStack.push(cmd);
        return true;
    }

    public boolean redo() {
        if (redoStack.isEmpty()) return false;
        Command cmd = redoStack.pop();
        cmd.execute();
        undoStack.push(cmd);
        return true;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    public int undoCount() {
        return undoStack.size();
    }

    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }
}
