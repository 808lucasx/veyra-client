//! The optional `mesh.json` next to an OBJ: where the model sits and which objects move on
//! their own bones.

use serde_json::{Map, Value};

pub(crate) const ROOT: &str = "mesh";
const BLOCK_PIXELS: f32 = 16.0;
const MAX_BONES: usize = 64;
const MAX_TEXTURE: u64 = 4096;
/// A bone under one of these follows the player's, as an emote's props do.
const PLAYER_BONES: [&str; 8] = [
	"root", "head", "hat", "body", "rightArm", "leftArm", "rightLeg", "leftLeg",
];

#[derive(Debug, Default)]
pub(crate) struct Bone {
	pub(crate) name: String,
	pub(crate) pivot: [f32; 3],
	pub(crate) parent: Option<String>,
	objects: Vec<String>,
}

#[derive(Debug)]
pub(crate) struct Layout {
	pub(crate) scale: f32,
	pub(crate) offset: [f32; 3],
	pub(crate) bones: Vec<Bone>,
	/// Width and height of one frame of the texture, if the layout says.
	pub(crate) texture_size: Option<[u32; 2]>,
}

impl Layout {
	/// Also gives a bone to each loose object named for glowing, which plusrenderer lights
	/// by bone name.
	pub(crate) fn parse(json: Option<&[u8]>, objects: &[String]) -> Result<Self, String> {
		let root = match json {
			Some(json) => serde_json::from_slice(json).map_err(|err| err.to_string())?,
			None => Value::Object(Map::new()),
		};
		let root = root.as_object().ok_or("mesh.json is not an object")?;
		let mut bones = vec![Bone {
			name: ROOT.into(),
			..Bone::default()
		}];
		if let Some(listed) = root.get("bones") {
			for (name, bone) in listed.as_object().ok_or("bones is not an object")? {
				let bone = read_bone(name, bone)?;
				if name == ROOT {
					bones[0] = bone;
				} else {
					bones.push(bone);
				}
			}
		}
		let scale = match root.get("scale") {
			Some(scale) => scale.as_f64().ok_or("scale is not a number")? as f32,
			None => BLOCK_PIXELS,
		};
		if !(scale.is_finite() && scale > 0.0) {
			return Err("scale must be above zero".into());
		}
		let mut layout = Self {
			scale,
			offset: vector(root, "offset")?,
			bones,
			texture_size: texture_size(root)?,
		};
		layout.check_parents()?;
		for object in objects {
			if object.to_lowercase().contains("glow") && layout.bone_of(object) == 0 {
				layout.bones.push(Bone {
					name: object.clone(),
					parent: Some(ROOT.into()),
					..Bone::default()
				});
			}
		}
		if layout.bones.len() > MAX_BONES {
			return Err(format!("more than {MAX_BONES} bones"));
		}
		Ok(layout)
	}

	pub(crate) fn bone_of(&self, object: &str) -> usize {
		let owns = |bone: &Bone| {
			bone.name == object || bone.objects.iter().any(|name| name == object)
		};
		self.bones.iter().position(owns).unwrap_or(0)
	}

	fn check_parents(&self) -> Result<(), String> {
		let find = |name: &str| self.bones.iter().find(|bone| bone.name == name);
		for bone in &self.bones {
			let (mut at, mut depth) = (bone, 0);
			while let Some(parent) = &at.parent {
				at = match find(parent) {
					Some(parent) => parent,
					None if PLAYER_BONES.contains(&parent.as_str()) => break,
					None => {
						return Err(format!(
							"bone {} has no parent called {parent}",
							at.name
						));
					}
				};
				depth += 1;
				if depth > self.bones.len() {
					return Err(format!("bone {} is its own parent", bone.name));
				}
			}
		}
		Ok(())
	}
}

fn read_bone(name: &str, value: &Value) -> Result<Bone, String> {
	let bone = value
		.as_object()
		.ok_or_else(|| format!("bone {name} is not an object"))?;
	let parent = match bone.get("parent") {
		Some(parent) => Some(text(parent)?),
		None => (name != ROOT).then(|| ROOT.to_owned()),
	};
	let objects = match bone.get("objects") {
		Some(objects) => {
			let objects = objects.as_array().ok_or("objects is not a list")?;
			objects.iter().map(text).collect::<Result<_, _>>()?
		}
		None => Vec::new(),
	};
	Ok(Bone {
		name: name.to_owned(),
		pivot: vector(bone, "pivot")?,
		parent,
		objects,
	})
}

fn text(value: &Value) -> Result<String, String> {
	let text = value.as_str().ok_or("expected a name")?;
	Ok(text.to_owned())
}

fn vector(from: &Map<String, Value>, key: &str) -> Result<[f32; 3], String> {
	let Some(value) = from.get(key) else {
		return Ok([0.0; 3]);
	};
	let number = |value: &Value| {
		let number = value.as_f64()? as f32;
		number.is_finite().then_some(number)
	};
	let numbers: Option<Vec<f32>> = value
		.as_array()
		.and_then(|values| values.iter().map(number).collect());
	numbers
		.and_then(|numbers| numbers.try_into().ok())
		.ok_or_else(|| format!("{key} needs three numbers"))
}

fn texture_size(root: &Map<String, Value>) -> Result<Option<[u32; 2]>, String> {
	let Some(value) = root.get("texture_size") else {
		return Ok(None);
	};
	let pixels = |value: &Value| {
		let pixels = value.as_u64()?;
		(1..=MAX_TEXTURE).contains(&pixels).then_some(pixels as u32)
	};
	let size: Option<Vec<u32>> = value
		.as_array()
		.and_then(|values| values.iter().map(pixels).collect());
	size.and_then(|size| size.try_into().ok())
		.map(Some)
		.ok_or_else(|| "texture_size needs a width and a height".into())
}
