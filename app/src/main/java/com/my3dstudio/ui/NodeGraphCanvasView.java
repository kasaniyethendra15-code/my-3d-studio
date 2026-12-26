package com.my3dstudio.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

import com.my3dstudio.nodes.NodeGraph;

import java.util.List;
import java.util.Locale;

/**
 * Interactive touch-driven visual Geometry Nodes DAG canvas rendered over the live NodeGraph:
 *  - Dotted studio backdrop
 *  - Smooth cubic Bezier noodle links between typed GEOM sockets
 *  - 1-finger drag on a node moves it; 1-finger drag on canvas pans; 2-finger pinch zooms
 *  - Tap a node to toggle optional nodes (Subdivide / Array Instance) & highlight active node
 */
public final class NodeGraphCanvasView extends View {
    public interface Listener {
        void onGraphChanged();
    }

    private static final float NODE_W = 190f;
    private static final float NODE_H = 112f;

    private final NodeGraph graph;
    private final Listener listener;

    private float panX = 24f;
    private float panY = 80f;
    private float zoom = 1.0f;

    private NodeGraph.Node draggingNode = null;
    private NodeGraph.Node selectedNode = null;
    private float lastX, lastY, downX, downY;
    private boolean moved = false;
    private float prevSpan = 0f;

    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint headerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wirePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint socketPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    public NodeGraphCanvasView(Context ctx, NodeGraph graph, Listener listener) {
        super(ctx);
        this.graph = graph;
        this.listener = listener;

        gridPaint.setColor(Color.parseColor("#2A303D"));
        gridPaint.setStrokeWidth(2f);

        cardPaint.setColor(Color.parseColor("#EE1E232D"));
        cardPaint.setStyle(Paint.Style.FILL);

        headerPaint.setColor(Color.parseColor("#FF2A3240"));
        headerPaint.setStyle(Paint.Style.FILL);

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(2.5f);

        textPaint.setColor(Color.parseColor("#F1F4F8"));
        textPaint.setTextSize(17f);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        subPaint.setColor(Color.parseColor("#9BA4B5"));
        subPaint.setTextSize(13f);
        subPaint.setTypeface(Typeface.MONOSPACE);

        wirePaint.setColor(Color.parseColor("#52C472"));
        wirePaint.setStyle(Paint.Style.STROKE);
        wirePaint.setStrokeWidth(4f);

        socketPaint.setColor(Color.parseColor("#52C472"));
        socketPaint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(Color.parseColor("#F212151B"));

        // Dotted canvas grid
        float step = 48f * zoom;
        if (step >= 12f) {
            float startX = ((panX % step) + step) % step;
            float startY = ((panY % step) + step) % step;
            for (float x = startX; x < getWidth(); x += step) {
                for (float y = startY; y < getHeight(); y += step) {
                    canvas.drawCircle(x, y, 2f, gridPaint);
                }
            }
        }

        canvas.save();
        canvas.translate(panX, panY);
        canvas.scale(zoom, zoom);

        List<NodeGraph.Node> nodes = graph.getNodes();
        // 1. Cubic Bezier noodle connections
        for (NodeGraph.Node dst : nodes) {
            for (String srcId : dst.inputNodeIds) {
                NodeGraph.Node src = graph.getNode(srcId);
                if (src == null) continue;
                float x1 = src.canvasX + NODE_W;
                float y1 = src.canvasY + NODE_H * 0.56f;
                float x2 = dst.canvasX;
                float y2 = dst.canvasY + NODE_H * 0.56f;
                float cx = Math.max(45f, Math.abs(x2 - x1) * 0.45f);
                path.reset();
                path.moveTo(x1, y1);
                path.cubicTo(x1 + cx, y1, x2 - cx, y2, x2, y2);
                wirePaint.setAlpha(dst.enabled && src.enabled ? 235 : 95);
                canvas.drawPath(path, wirePaint);
            }
        }

        // 2. Node cards
        for (NodeGraph.Node n : nodes) {
            boolean sel = (n == selectedNode);
            rect.set(n.canvasX, n.canvasY, n.canvasX + NODE_W, n.canvasY + NODE_H);
            cardPaint.setAlpha(n.enabled ? 245 : 150);
            canvas.drawRoundRect(rect, 14f, 14f, cardPaint);

            // Header band
            int hdrColor = headerColorFor(n.type);
            headerPaint.setColor(n.enabled ? hdrColor : Color.parseColor("#353A44"));
            canvas.save();
            path.reset();
            path.addRoundRect(rect, 14f, 14f, Path.Direction.CW);
            canvas.clipPath(path);
            canvas.drawRect(n.canvasX, n.canvasY, n.canvasX + NODE_W, n.canvasY + 36f, headerPaint);
            canvas.restore();

            borderPaint.setColor(sel ? Color.parseColor("#F08C3A") : Color.parseColor("#44FFFFFF"));
            canvas.drawRoundRect(rect, 14f, 14f, borderPaint);

            canvas.drawText(n.label, n.canvasX + 12f, n.canvasY + 24f, textPaint);
            canvas.drawText(summaryFor(n), n.canvasX + 12f, n.canvasY + 62f, subPaint);
            canvas.drawText(n.enabled ? "ACTIVE" : "BYPASSED", n.canvasX + 12f, n.canvasY + 88f, subPaint);

            // Sockets
            if (n.type != NodeGraph.NodeType.PRIMITIVE) {
                canvas.drawCircle(n.canvasX, n.canvasY + NODE_H * 0.56f, 8f, socketPaint);
            }
            if (n.type != NodeGraph.NodeType.OUTPUT) {
                canvas.drawCircle(n.canvasX + NODE_W, n.canvasY + NODE_H * 0.56f, 8f, socketPaint);
            }
        }
        canvas.restore();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int ptrs = e.getPointerCount();

        if (action == MotionEvent.ACTION_POINTER_DOWN && ptrs >= 2) {
            draggingNode = null;
            prevSpan = span(e);
            return true;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            downX = lastX = e.getX(0);
            downY = lastY = e.getY(0);
            moved = false;
            float gx = (lastX - panX) / zoom;
            float gy = (lastY - panY) / zoom;
            draggingNode = hitTest(gx, gy);
            if (draggingNode != null) selectedNode = draggingNode;
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (ptrs >= 2) {
                float s = span(e);
                if (prevSpan > 12f && s > 12f) {
                    zoom = Math.max(0.45f, Math.min(2.0f, zoom * (s / prevSpan)));
                }
                prevSpan = s;
                invalidate();
                return true;
            }
            float x = e.getX(0), y = e.getY(0);
            float dx = x - lastX, dy = y - lastY;
            if (Math.hypot(x - downX, y - downY) > 12f) moved = true;
            if (draggingNode != null) {
                draggingNode.canvasX += dx / zoom;
                draggingNode.canvasY += dy / zoom;
            } else {
                panX += dx;
                panY += dy;
            }
            lastX = x; lastY = y;
            invalidate();
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (!moved && draggingNode != null
                    && draggingNode.type != NodeGraph.NodeType.PRIMITIVE
                    && draggingNode.type != NodeGraph.NodeType.OUTPUT) {
                draggingNode.enabled = !draggingNode.enabled;
                graph.invalidate();
                if (listener != null) listener.onGraphChanged();
            }
            draggingNode = null;
            invalidate();
            return true;
        }
        return false;
    }

    private NodeGraph.Node hitTest(float gx, float gy) {
        List<NodeGraph.Node> nodes = graph.getNodes();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            NodeGraph.Node n = nodes.get(i);
            if (gx >= n.canvasX && gx <= n.canvasX + NODE_W
                    && gy >= n.canvasY && gy <= n.canvasY + NODE_H) {
                return n;
            }
        }
        return null;
    }

    private static float span(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1);
        float dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private static int headerColorFor(NodeGraph.NodeType t) {
        switch (t) {
            case PRIMITIVE:      return Color.parseColor("#2A5E42");
            case SUBDIVIDE:      return Color.parseColor("#2F4E7A");
            case DISPLACE:       return Color.parseColor("#7A4D2A");
            case TRANSFORM:      return Color.parseColor("#543A7A");
            case ARRAY_INSTANCE: return Color.parseColor("#2B6A6A");
            case OUTPUT:         return Color.parseColor("#8C4A26");
            default:             return Color.parseColor("#2A3240");
        }
    }

    private static String summaryFor(NodeGraph.Node n) {
        switch (n.type) {
            case PRIMITIVE:      return n.primitiveType.displayName;
            case SUBDIVIDE:      return String.format(Locale.US, "Lv %.0f", n.getFloat("levels", 1f));
            case DISPLACE:       return String.format(Locale.US, "Str %.2f Frq %.1f", n.getFloat("strength", 0.18f), n.getFloat("frequency", 2.6f));
            case TRANSFORM:      return String.format(Locale.US, "Scale %.2f", n.getFloat("scale", 1f));
            case ARRAY_INSTANCE: return String.format(Locale.US, "Count %.0f", n.getFloat("count", 1f));
            case OUTPUT:         return "→ Scene Mesh";
            default:             return "";
        }
    }
}
