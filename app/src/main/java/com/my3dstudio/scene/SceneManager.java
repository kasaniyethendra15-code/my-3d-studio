package com.my3dstudio.scene;

import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Ray;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.core.math.Vec4;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.objects.ObjectManager;
import com.my3dstudio.transform.TransformSystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * SceneManager maintains the Scene Collection hierarchy, scene objects, visibility,
 * rename/duplicate/delete operations, active selection, raycast picking, and world-matrix propagation.
 */
public final class SceneManager {
    public static final class SceneObject {
        public final String id;
        public String name;
        public final ObjectManager.ObjectType type;
        public final TransformSystem transform = new TransformSystem();
        public MeshData mesh;
        public String materialId = "mat_default";
        public boolean visible = true;
        public String collectionId;
        public String parentId;
        private int meshVersion = 1;

        public SceneObject(String id, String name, ObjectManager.ObjectType type, String collectionId) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.collectionId = collectionId;
        }

        public int getMeshVersion() {
            return meshVersion;
        }

        public void setMesh(MeshData newMesh) {
            this.mesh = newMesh;
            this.meshVersion++;
        }
    }

    public static final class SceneCollection {
        public final String id;
        public String name;
        public boolean visible = true;
        public final List<String> objectIds = new ArrayList<>();

        public SceneCollection(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private final AtomicInteger nextId = new AtomicInteger(1);
    private final Map<String, SceneCollection> collections = new LinkedHashMap<>();
    private final Map<String, SceneObject> objects = new LinkedHashMap<>();
    private final String defaultCollectionId;
    private String selectedObjectId;

    public SceneManager() {
        defaultCollectionId = createCollection("Scene Collection").id;
    }

    public SceneCollection createCollection(String name) {
        String id = "col_" + nextId.getAndIncrement();
        SceneCollection col = new SceneCollection(id, name);
        collections.put(id, col);
        return col;
    }

    public SceneCollection getDefaultCollection() {
        return collections.get(defaultCollectionId);
    }

    public boolean setCollectionVisible(String collectionId, boolean visible) {
        SceneCollection col = collections.get(collectionId);
        if (col == null) {
            return false;
        }
        col.visible = visible;
        return true;
    }

    public boolean isEffectivelyVisible(SceneObject obj) {
        if (obj == null || !obj.visible) {
            return false;
        }
        SceneCollection col = collections.get(obj.collectionId);
        return col == null || col.visible;
    }

    public SceneObject createMeshObject(String name, MeshData mesh, String collectionId) {
        String colId = (collectionId != null && collections.containsKey(collectionId))
                ? collectionId
                : defaultCollectionId;
        String id = "obj_" + nextId.getAndIncrement();
        SceneObject obj = new SceneObject(id, name, ObjectManager.ObjectType.MESH, colId);
        obj.mesh = mesh;
        objects.put(id, obj);
        collections.get(colId).objectIds.add(id);
        return obj;
    }

    public SceneObject createDefaultSceneCube() {
        SceneObject cube = createMeshObject("Cube", ObjectManager.createCube(2.0f), defaultCollectionId);
        cube.transform.setPosition(0f, 1.0f, 0f);
        selectedObjectId = cube.id;
        return cube;
    }

    public SceneObject duplicateObject(String sourceId, String newMaterialId) {
        SceneObject src = objects.get(sourceId);
        if (src == null || src.mesh == null) {
            return null;
        }
        SceneObject copy = createMeshObject(src.name + " Copy", src.mesh, src.collectionId);
        Vec3 pos = src.transform.getPosition();
        Vec3 rot = src.transform.getRotationEulerDeg();
        Vec3 scl = src.transform.getScale();
        copy.transform.setPosition(pos.x + 1.25f, pos.y, pos.z);
        copy.transform.setRotationEulerDeg(rot.x, rot.y, rot.z);
        copy.transform.setScale(scl.x, scl.y, scl.z);
        copy.materialId = (newMaterialId != null) ? newMaterialId : src.materialId;
        copy.visible = src.visible;
        selectedObjectId = copy.id;
        return copy;
    }

    public boolean renameObject(String objectId, String newName) {
        SceneObject obj = objects.get(objectId);
        if (obj == null || newName == null || newName.trim().isEmpty()) {
            return false;
        }
        obj.name = newName.trim();
        return true;
    }

    public boolean setObjectVisible(String objectId, boolean visible) {
        SceneObject obj = objects.get(objectId);
        if (obj == null) {
            return false;
        }
        obj.visible = visible;
        return true;
    }

    public boolean deleteObject(String objectId) {
        SceneObject obj = objects.remove(objectId);
        if (obj == null) {
            return false;
        }
        SceneCollection col = collections.get(obj.collectionId);
        if (col != null) {
            col.objectIds.remove(objectId);
        }
        if (objectId.equals(selectedObjectId)) {
            selectedObjectId = null;
        }
        return true;
    }

    public void restoreObject(SceneObject obj) {
        if (obj == null || objects.containsKey(obj.id)) {
            return;
        }
        objects.put(obj.id, obj);
        SceneCollection col = collections.get(obj.collectionId);
        if (col != null && !col.objectIds.contains(obj.id)) {
            col.objectIds.add(obj.id);
        }
        selectedObjectId = obj.id;
    }

    public SceneObject getObject(String objectId) {
        return objects.get(objectId);
    }

    public List<SceneObject> getAllObjects() {
        return Collections.unmodifiableList(new ArrayList<>(objects.values()));
    }

    public List<SceneObject> getObjectsInCollection(String collectionId) {
        List<SceneObject> list = new ArrayList<>();
        SceneCollection col = collections.get(collectionId);
        if (col == null) {
            return list;
        }
        for (String id : col.objectIds) {
            SceneObject obj = objects.get(id);
            if (obj != null) {
                list.add(obj);
            }
        }
        return list;
    }

    public List<SceneCollection> getCollections() {
        return Collections.unmodifiableList(new ArrayList<>(collections.values()));
    }

    public void setSelectedObjectId(String id) {
        if (id == null || objects.containsKey(id)) {
            this.selectedObjectId = id;
        }
    }

    public String getSelectedObjectId() {
        return selectedObjectId;
    }

    public SceneObject getSelectedObject() {
        return selectedObjectId != null ? objects.get(selectedObjectId) : null;
    }

    public void updateWorldMatrices() {
        for (SceneObject obj : objects.values()) {
            Mat4 parentWorld = null;
            if (obj.parentId != null) {
                SceneObject parent = objects.get(obj.parentId);
                if (parent != null) {
                    parentWorld = parent.transform.computeWorldMatrix(null);
                }
            }
            obj.transform.computeWorldMatrix(parentWorld);
        }
    }

    /**
     * Picks the closest visible mesh object intersected by {@code worldRay} using
     * local-space AABB slab testing (supports arbitrary TRS transformations).
     */
    public SceneObject pickObject(Ray worldRay) {
        updateWorldMatrices();
        SceneObject best = null;
        float bestDist = Float.POSITIVE_INFINITY;
        for (SceneObject obj : objects.values()) {
            if (!isEffectivelyVisible(obj) || obj.mesh == null) {
                continue;
            }
            Mat4 world = obj.transform.getCachedWorldMatrix();
            Mat4 invWorld = world.inverted();
            if (invWorld == null) {
                continue;
            }
            Vec3 localOrig = invWorld.transformPoint(worldRay.origin);
            Vec4 dir4 = invWorld.transform(new Vec4(worldRay.direction.x, worldRay.direction.y, worldRay.direction.z, 0f));
            Vec3 localDir = new Vec3(dir4.x, dir4.y, dir4.z);
            if (localDir.lengthSq() < 1e-8f) {
                continue;
            }
            Ray localRay = new Ray(localOrig, localDir);
            float tLocal = obj.mesh.bounds.intersect(localRay);
            if (tLocal >= 0f) {
                Vec3 hitWorld = world.transformPoint(localRay.pointAt(tLocal));
                float worldDist = worldRay.origin.distanceTo(hitWorld);
                if (worldDist < bestDist) {
                    bestDist = worldDist;
                    best = obj;
                }
            }
        }
        return best;
    }

    public int getTotalVisibleTriangles() {
        int total = 0;
        for (SceneObject obj : objects.values()) {
            if (isEffectivelyVisible(obj) && obj.mesh != null) {
                total += obj.mesh.getTriangleCount();
            }
        }
        return total;
    }
}
