package com.example.game3d

import android.content.res.AssetManager
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/**
 * Interleaved triangle mesh ready for OpenGL ES 2.0 VBO upload:
 * stride = 8 floats = [x, y, z, nx, ny, nz, u, v].
 */
data class GlMeshData(
    val vertices: FloatArray,
    val vertexCount: Int,
    val height: Float,
    val bodyVertices: FloatArray = vertices,
    val bodyVertexCount: Int = vertexCount,
    val wheelVertices: FloatArray = FloatArray(0),
    val wheelVertexCount: Int = 0,
)

/**
 * Zero-dependency glTF 2.0 (.gltf + .bin) loader tailored for the KayKit CityBits
 * assets bundled in MyLife-v23 (`models/buildings/`, `models/cars/`, `models/props/`).
 *
 * Mirrors Godot's `fit_model(scene, targetSize)`: scales uniformly so the larger XZ
 * footprint equals `targetSize`, centers X/Z around 0, and rests min.y flush on y = 0.
 */
object GltfMeshLoader {

    fun loadFittedMesh(
        assets: AssetManager,
        gltfAssetPath: String,
        targetSize: Float,
        rotateY180: Boolean = false,
        separateCarBody: Boolean = false,
    ): GlMeshData? {
        return try {
            val jsonText = assets.open(gltfAssetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(jsonText)
            val parentDir = gltfAssetPath.substringBeforeLast('/', "")
            val buffersArr = root.getJSONArray("buffers")
            val binUri = buffersArr.getJSONObject(0).getString("uri")
            val binPath = if (parentDir.isEmpty()) binUri else "$parentDir/$binUri"
            val binBytes = assets.open(binPath).use { it.readBytes() }
            val bin = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN)

            val bufferViews = root.getJSONArray("bufferViews")
            val accessors = root.getJSONArray("accessors")
            val meshes = root.getJSONArray("meshes")
            val nodes = root.getJSONArray("nodes")
            val scenes = root.getJSONArray("scenes")
            val sceneNodes = scenes.getJSONObject(root.optInt("scene", 0)).getJSONArray("nodes")

            val allTris = FloatArrayList(4096)
            val bodyTris = if (separateCarBody) FloatArrayList(4096) else allTris
            val wheelTris = if (separateCarBody) FloatArrayList(2048) else null

            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            var minZ = Float.POSITIVE_INFINITY
            var maxZ = Float.NEGATIVE_INFINITY

            fun visitNode(nodeIdx: Int, tx: Float, ty: Float, tz: Float) {
                val node = nodes.getJSONObject(nodeIdx)
                val tr = node.optJSONArray("translation")
                val ntx = tx + (tr?.optDouble(0, 0.0)?.toFloat() ?: 0f)
                val nty = ty + (tr?.optDouble(1, 0.0)?.toFloat() ?: 0f)
                val ntz = tz + (tr?.optDouble(2, 0.0)?.toFloat() ?: 0f)
                val nodeName = node.optString("name", "")
                val isWheel = nodeName.contains("wheel", ignoreCase = true)

                if (node.has("mesh")) {
                    val mesh = meshes.getJSONObject(node.getInt("mesh"))
                    val prims = mesh.getJSONArray("primitives")
                    for (pi in 0 until prims.length()) {
                        val prim = prims.getJSONObject(pi)
                        val attrs = prim.getJSONObject("attributes")
                        val posAcc = accessors.getJSONObject(attrs.getInt("POSITION"))
                        val normAcc = if (attrs.has("NORMAL")) accessors.getJSONObject(attrs.getInt("NORMAL")) else null
                        val uvAcc = if (attrs.has("TEXCOORD_0")) accessors.getJSONObject(attrs.getInt("TEXCOORD_0")) else null
                        val idxAcc = if (prim.has("indices")) accessors.getJSONObject(prim.getInt("indices")) else null

                        val posOff = accessorByteOffset(posAcc, bufferViews)
                        val normOff = normAcc?.let { accessorByteOffset(it, bufferViews) } ?: -1
                        val uvOff = uvAcc?.let { accessorByteOffset(it, bufferViews) } ?: -1
                        val vertCount = posAcc.getInt("count")

                        val posStride = accessorStride(posAcc, bufferViews, 12)
                        val normStride = normAcc?.let { accessorStride(it, bufferViews, 12) } ?: 12
                        val uvStride = uvAcc?.let { accessorStride(it, bufferViews, 8) } ?: 8

                        val targetList = if (separateCarBody && isWheel && wheelTris != null) wheelTris else bodyTris

                        fun emitVertex(vi: Int) {
                            val po = posOff + vi * posStride
                            var vx = bin.getFloat(po) + ntx
                            val vy = bin.getFloat(po + 4) + nty
                            var vz = bin.getFloat(po + 8) + ntz

                            var nx = 0f
                            var ny = 1f
                            var nz = 0f
                            if (normOff >= 0) {
                                val no = normOff + vi * normStride
                                nx = bin.getFloat(no)
                                ny = bin.getFloat(no + 4)
                                nz = bin.getFloat(no + 8)
                            }
                            if (rotateY180) {
                                vx = -vx
                                vz = -vz
                                nx = -nx
                                nz = -nz
                            }

                            val u: Float
                            val v: Float
                            if (uvOff >= 0) {
                                val uo = uvOff + vi * uvStride
                                u = bin.getFloat(uo)
                                v = bin.getFloat(uo + 4)
                            } else {
                                u = 0f
                                v = 0f
                            }

                            minX = min(minX, vx)
                            maxX = max(maxX, vx)
                            minY = min(minY, vy)
                            maxY = max(maxY, vy)
                            minZ = min(minZ, vz)
                            maxZ = max(maxZ, vz)

                            targetList.add(vx)
                            targetList.add(vy)
                            targetList.add(vz)
                            targetList.add(nx)
                            targetList.add(ny)
                            targetList.add(nz)
                            targetList.add(u)
                            targetList.add(v)
                            if (separateCarBody) {
                                allTris.add(vx)
                                allTris.add(vy)
                                allTris.add(vz)
                                allTris.add(nx)
                                allTris.add(ny)
                                allTris.add(nz)
                                allTris.add(u)
                                allTris.add(v)
                            }
                        }

                        if (idxAcc != null) {
                            val idxOff = accessorByteOffset(idxAcc, bufferViews)
                            val idxCount = idxAcc.getInt("count")
                            val ct = idxAcc.getInt("componentType")
                            for (ii in 0 until idxCount) {
                                val vi = when (ct) {
                                    5123 -> bin.getShort(idxOff + ii * 2).toInt() and 0xFFFF // UNSIGNED_SHORT
                                    5125 -> bin.getInt(idxOff + ii * 4) // UNSIGNED_INT
                                    else -> bin.get(idxOff + ii).toInt() and 0xFF // UNSIGNED_BYTE
                                }
                                emitVertex(vi)
                            }
                        } else {
                            for (vi in 0 until vertCount) emitVertex(vi)
                        }
                    }
                }

                val children = node.optJSONArray("children")
                if (children != null) {
                    for (ci in 0 until children.length()) {
                        visitNode(children.getInt(ci), ntx, nty, ntz)
                    }
                }
            }

            for (si in 0 until sceneNodes.length()) {
                visitNode(sceneNodes.getInt(si), 0f, 0f, 0f)
            }

            if (allTris.size < 24 || !minX.isFinite()) return null

            val sizeX = (maxX - minX).coerceAtLeast(0.001f)
            val sizeY = (maxY - minY).coerceAtLeast(0.001f)
            val sizeZ = (maxZ - minZ).coerceAtLeast(0.001f)
            val k = targetSize / max(sizeX, sizeZ).coerceAtLeast(0.01f)
            val centerX = (minX + maxX) * 0.5f
            val centerZ = (minZ + maxZ) * 0.5f

            fun normalize(arr: FloatArray) {
                var i = 0
                while (i < arr.size) {
                    arr[i] = (arr[i] - centerX) * k
                    arr[i + 1] = (arr[i + 1] - minY) * k
                    arr[i + 2] = (arr[i + 2] - centerZ) * k
                    i += 8
                }
            }

            val allArr = allTris.toFloatArray()
            normalize(allArr)

            if (separateCarBody && wheelTris != null) {
                val bArr = bodyTris.toFloatArray()
                val wArr = wheelTris.toFloatArray()
                normalize(bArr)
                normalize(wArr)
                GlMeshData(
                    vertices = allArr,
                    vertexCount = allArr.size / 8,
                    height = sizeY * k,
                    bodyVertices = bArr,
                    bodyVertexCount = bArr.size / 8,
                    wheelVertices = wArr,
                    wheelVertexCount = wArr.size / 8,
                )
            } else {
                GlMeshData(
                    vertices = allArr,
                    vertexCount = allArr.size / 8,
                    height = sizeY * k,
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun accessorByteOffset(acc: JSONObject, bufferViews: JSONArray): Int {
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        return bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
    }

    private fun accessorStride(acc: JSONObject, bufferViews: JSONArray, defaultStride: Int): Int {
        val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
        val explicit = bv.optInt("byteStride", 0)
        return if (explicit > 0) explicit else defaultStride
    }

    private class FloatArrayList(initialCapacity: Int) {
        private var data = FloatArray(initialCapacity)
        var size = 0
            private set

        fun add(v: Float) {
            if (size >= data.size) {
                data = data.copyOf(data.size * 2)
            }
            data[size++] = v
        }

        fun toFloatArray(): FloatArray = data.copyOf(size)
    }
}
