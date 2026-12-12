//! OBJ cosmetics for hosts of plusrenderer, which only reads Bedrock cubes.
//!
//! [`take`] swaps a bundle's `.obj` for a geometry file that holds the model's bones with
//! one-face marker cubes in them, so plusrenderer attaches and animates them. [`faces`]
//! then puts the model's faces on the posed bones in place of the markers, and [`draw`]
//! paints them. The game client does the same in `MeshBundles.kt`, so change both together.

mod layout;
mod obj;
mod raster;
#[cfg(test)]
mod tests;

use layout::Layout;
use obj::Obj;
pub use raster::{Texture, Viewport, draw};
use serde_json::{Value, json};

const LAYOUT: &str = "mesh.json";
const MODEL: &str = ".obj";
const GEOMETRY: &str = ".geo.json";
const MAX_MODEL_BYTES: usize = 4 * 1024 * 1024;
/// Larger than any texture, so a PNG is never taken for an animated sheet unless the
/// layout declares one.
const UNDECLARED: [u32; 2] = [8192; 2];

#[derive(Debug)]
struct Marker {
	bone: usize,
	left: bool,
	sum: f32,
	quads: u32,
}

#[derive(Debug)]
pub struct Model {
	obj: Obj,
	layout: Layout,
	/// A bone's halves are marked apart, since plusrenderer picks the leg or arm by the
	/// side a cube is on.
	markers: Vec<Marker>,
	quad_markers: Vec<usize>,
}

/// Takes the OBJ out of a bundle's files and leaves the geometry plusrenderer reads in its
/// place. `None`, and nothing changed, if it has no OBJ or has Bedrock geometry as well.
pub fn take<T: AsRef<[u8]> + From<Vec<u8>>>(
	files: &mut Vec<(String, T)>,
) -> Result<Option<Model>, String> {
	let is_geometry =
		|name: &str| name.ends_with(GEOMETRY) && !name.ends_with("player.geo.json");
	let names = || {
		let names = files.iter().map(|(name, _)| name.as_str());
		names.filter(|name| !name.split('/').any(|part| part.starts_with("._")))
	};
	if names().any(is_geometry) {
		return Ok(None);
	}
	let Some(name) = names()
		.filter(|name| name.to_ascii_lowercase().ends_with(MODEL))
		.min()
		.map(str::to_owned)
	else {
		return Ok(None);
	};
	let read = |wanted: &str| {
		let file = files.iter().find(|(name, _)| name == wanted);
		file.map(|(_, data)| data.as_ref())
	};
	let model = Model::parse(read(&name).unwrap_or_default(), read(LAYOUT))
		.map_err(|err| format!("{name} can't be used: {err}"))?;
	files.retain(|(file, _)| *file != name && file != LAYOUT);
	let stem = &name[..name.len() - MODEL.len()];
	let geometry = model.geometry().to_string().into_bytes();
	files.push((format!("{stem}{GEOMETRY}"), geometry.into()));
	Ok(Some(model))
}

impl Model {
	fn parse(obj: &[u8], layout: Option<&[u8]>) -> Result<Self, String> {
		if obj.len() > MAX_MODEL_BYTES {
			return Err("it is larger than 4 MiB".into());
		}
		let obj = Obj::parse(&String::from_utf8_lossy(obj))?;
		let layout = Layout::parse(layout, &obj.objects)?;
		let mut markers: Vec<Marker> = Vec::new();
		let mut quad_markers = Vec::with_capacity(obj.quads.len());
		for quad in &obj.quads {
			let bone = layout.bone_of(&obj.objects[quad.object]);
			let x = quad.corners.map(|point| place(&layout, point)[0]);
			let x = x.iter().sum::<f32>() / 4.0;
			let left = x >= 0.0;
			let known = markers
				.iter()
				.position(|m| m.bone == bone && m.left == left);
			let index = known.unwrap_or_else(|| {
				markers.push(Marker {
					bone,
					left,
					sum: 0.0,
					quads: 0,
				});
				markers.len() - 1
			});
			markers[index].sum += x;
			markers[index].quads += 1;
			quad_markers.push(index);
		}
		Ok(Self {
			obj,
			layout,
			markers,
			quad_markers,
		})
	}

	/// How many faces it draws.
	pub fn quads(&self) -> usize {
		self.obj.quads.len()
	}

	/// How many faces plusrenderer counts in its place.
	pub fn markers(&self) -> usize {
		self.markers.len()
	}

	fn geometry(&self) -> Value {
		let [width, height] = self.layout.texture_size.unwrap_or(UNDECLARED);
		// its height says which marker it is
		let cube = |(index, marker): (usize, &Marker)| {
			json!({
				"origin": [marker.sum / marker.quads as f32 - 0.5, index, 0],
				"size": [1, 0, 1],
				"uv": {"up": {"uv": [0, 0], "uv_size": [width, height]}},
			})
		};
		let mut bones = Vec::new();
		for (index, bone) in self.layout.bones.iter().enumerate() {
			let markers = self.markers.iter().enumerate();
			let cubes: Vec<Value> =
				markers.filter(|(_, m)| m.bone == index).map(cube).collect();
			let [x, y, z] = bone.pivot;
			let mut out = json!({"name": bone.name, "pivot": [-x, y, z], "cubes": cubes});
			if let Some(parent) = &bone.parent {
				out["parent"] = json!(parent);
			}
			bones.push(out);
		}
		json!({"format_version": "1.12.0", "minecraft:geometry": [{
			"description": {
				"identifier": "geometry.veyra.mesh",
				"texture_width": width,
				"texture_height": height,
			},
			"bones": bones,
		}]})
	}
}

/// plusrenderer's model space looks the other way: half a turn around Y from a Blockbench
/// export.
fn place(layout: &Layout, point: [f32; 3]) -> [f32; 3] {
	let [x, y, z] = std::array::from_fn(|i| point[i] * layout.scale + layout.offset[i]);
	[-x, y, -z]
}

/// plusrenderer's `Skin` after `Scene::skin_frame`, with its transforms and sheet offsets.
pub struct Skin<'a> {
	pub positions: &'a [f32],
	pub normals: &'a [f32],
	pub uvs: &'a [f32],
	pub bones: &'a [u32],
	pub runs: &'a [Run],
	pub transforms: &'a [f32],
	pub offsets: &'a [f32],
}

/// A `MeshRun`: the scene slot it draws, and its first and number of quads.
#[derive(Clone, Copy, Debug)]
pub struct Run {
	pub slot: u32,
	pub start: u32,
	pub count: u32,
	pub cull: bool,
}

/// A posed quad in plusrenderer's model space.
#[derive(Clone, Debug, PartialEq)]
pub struct Face {
	pub corners: [[f32; 3]; 4],
	pub normal: [f32; 3],
	pub uvs: [[f32; 2]; 4],
	/// The scene slot, which is also its texture.
	pub slot: u32,
	/// Whether only its front is drawn, as for the player.
	pub cull: bool,
}

/// Everything in the scene, with each slot in `models` drawn from its OBJ.
pub fn faces(skin: &Skin, models: &[(u32, &Model)]) -> Result<Vec<Face>, String> {
	let mut out = Vec::new();
	for (run, &offset) in skin.runs.iter().zip(skin.offsets) {
		let quads = run.start as usize..(run.start + run.count) as usize;
		let Some((_, model)) = models.iter().find(|(slot, _)| *slot == run.slot) else {
			out.extend(quads.map(|quad| {
				let points = corners(skin.positions, quad);
				let normals = corners(skin.normals, quad);
				let uvs = corners(skin.uvs, quad);
				face(run, &bone(skin, quad), points, normals, uvs, offset)
			}));
			continue;
		};

		let mut bones = vec![None; model.markers.len()];
		for quad in quads.clone() {
			let marker = skin.positions[quad * 12 + 1].round() as usize;
			let slot = bones.get_mut(marker).ok_or("plusrenderer moved a marker")?;
			*slot = Some(bone(skin, quad));
		}
		// a marker covers one declared frame, so it shows what share of the texture
		// plusrenderer gives a frame
		let share = match model.layout.texture_size {
			Some(_) => {
				let [a, _, c, _] = corners::<2>(skin.uvs, quads.start);
				[(c[0] - a[0]).abs(), (c[1] - a[1]).abs()]
			}
			None => [1.0; 2],
		};
		for (quad, &marker) in model.obj.quads.iter().zip(&model.quad_markers) {
			let bone = bones[marker].ok_or("plusrenderer dropped a bone of the model")?;
			let points = quad.corners.map(|point| place(&model.layout, point));
			let normals = quad.normals.map(|[x, y, z]| [-x, y, -z]);
			let uvs = quad.uvs.map(|[u, v]| [u * share[0], v * share[1]]);
			out.push(face(run, &bone, points, normals, uvs, offset));
		}
	}
	Ok(out)
}

fn corners<const N: usize>(values: &[f32], quad: usize) -> [[f32; N]; 4] {
	std::array::from_fn(|i| std::array::from_fn(|k| values[(quad * 4 + i) * N + k]))
}

/// The 3x4 row-major transform of the bone a quad is on.
fn bone(skin: &Skin, quad: usize) -> [f32; 12] {
	let at = skin.bones[quad * 4] as usize * 12;
	std::array::from_fn(|i| skin.transforms[at + i])
}

fn face(
	run: &Run,
	bone: &[f32; 12],
	points: [[f32; 3]; 4],
	normals: [[f32; 3]; 4],
	uvs: [[f32; 2]; 4],
	offset: f32,
) -> Face {
	let normal = std::array::from_fn(|i| normals.iter().map(|normal| normal[i]).sum());
	Face {
		corners: points.map(|point| apply(bone, point, 1.0)),
		normal: apply(bone, normal, 0.0),
		uvs: uvs.map(|[u, v]| [u, v + offset]),
		slot: run.slot,
		cull: run.cull,
	}
}

/// `w` is 1 for a point and 0 for a direction.
fn apply(m: &[f32; 12], [x, y, z]: [f32; 3], w: f32) -> [f32; 3] {
	std::array::from_fn(|row| {
		let m = &m[row * 4..];
		m[0] * x + m[1] * y + m[2] * z + m[3] * w
	})
}
