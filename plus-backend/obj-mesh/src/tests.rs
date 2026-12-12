use super::{obj::MAX_QUADS, *};

const PLATE: &str = "o plate\nv 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\n\
	vt 0 0\nvt 1 0\nvt 1 1\nvt 0 1\nf 1/1 2/2 3/3 4/4";
const STILL: [f32; 12] = [1., 0., 0., 0., 0., 1., 0., 0., 0., 0., 1., 0.];

fn model(obj: &str, layout: &str) -> Result<Model, String> {
	Model::parse(obj.as_bytes(), Some(layout.as_bytes()))
}

#[test]
fn reads_quads_triangles_and_polygons() {
	let obj = Obj::parse(PLATE).unwrap();
	assert_eq!(obj.quads.len(), 1);
	assert_eq!(
		obj.quads[0].uvs,
		[[0.0, 1.0], [1.0, 1.0], [1.0, 0.0], [0.0, 0.0]]
	);
	assert_eq!(obj.quads[0].normals[0], [0.0, 0.0, 1.0]);
	let triangle = Obj::parse("v 0 0 0\nv 1 0 0\nv 1 1 0\nf -3 -2 -1").unwrap();
	assert_eq!(triangle.quads[0].corners[2], triangle.quads[0].corners[3]);
	let pentagon = "v 0 0 0\nv 1 0 0\nv 1 1 0\nv 0 1 0\nv 2 2 0\nf 1 2 3 4 5";
	assert_eq!(Obj::parse(pentagon).unwrap().quads.len(), 3);
}

#[test]
fn rejects_broken_models_and_layouts() {
	let point = "v 0 0 0\n";
	for bad in [
		"",
		"v 0 0",
		"v 0 0 nan",
		"f 1 2 3",
		"f 1 1",
		"f 0 1 1",
		"f 1 1 -9223372036854775808",
	] {
		assert!(Obj::parse(&format!("{point}{bad}")).is_err(), "{bad}");
	}
	let crowded = format!("{PLATE}{}", "\nf 1 2 3 4".repeat(MAX_QUADS));
	assert!(Obj::parse(&crowded).is_err());
	for bad in [
		"[]",
		"{",
		r#"{"scale":0}"#,
		r#"{"offset":[1,2]}"#,
		r#"{"texture_size":[16,0]}"#,
		r#"{"bones":{"a":{"parent":"missing"}}}"#,
		r#"{"bones":{"a":{"parent":"b"},"b":{"parent":"a"}}}"#,
	] {
		assert!(model(PLATE, bad).is_err(), "{bad}");
	}
	assert!(model(PLATE, r#"{"bones":{"plate":{"parent":"rightArm"}}}"#).is_ok());
}

#[test]
fn the_model_leaves_its_geometry_in_the_bundle() {
	let files = |names: &[&str]| -> Vec<(String, Vec<u8>)> {
		names
			.iter()
			.map(|name| (name.to_string(), PLATE.into()))
			.collect()
	};
	let mut bundle = files(&["models/hat.obj", "hat.png"]);
	bundle.push(("mesh.json".into(), b"{}".to_vec()));
	let model = take(&mut bundle).unwrap().unwrap();
	assert_eq!((model.quads(), model.markers()), (1, 1));
	let names: Vec<&str> = bundle.iter().map(|(name, _)| name.as_str()).collect();
	assert_eq!(names, ["hat.png", "models/hat.geo.json"]);

	for names in [
		&["hat.obj", "hat.geo.json"][..],
		&["hat.png"],
		&["__MACOSX/._hat.obj"],
	] {
		let mut bundle = files(names);
		assert!(take(&mut bundle).unwrap().is_none());
		assert_eq!(bundle.len(), names.len());
	}
	let mut broken = vec![("hat.obj".to_owned(), b"f 1 2 3".to_vec())];
	assert!(take(&mut broken).unwrap_err().contains("hat.obj"));
}

#[test]
fn bones_are_marked_per_side_and_glowing_objects_get_their_own() {
	let pair = "v 0.1 0 0\nv 0.2 0 0\nv 0.2 1 0\nv -0.1 0 0\nv -0.2 0 0\nv -0.2 1 0\n\
		o boots\nf 1 2 3\nf 4 5 6\no Lamp_Glow\nf 1 2 3";
	let model = model(pair, "{}").unwrap();
	let sides: Vec<_> = model.markers.iter().map(|m| (m.bone, m.left)).collect();
	assert_eq!(sides, [(0, false), (0, true), (1, false)]);
	assert_eq!(model.layout.bones[1].name, "Lamp_Glow");
}

/// One marker on bone 0 in slot 1, after a player quad on bone 1 in slot 0.
fn scene(model: &Model, offset: f32) -> Vec<Face> {
	let mut moved = STILL;
	moved[3] = 100.0;
	let mut uvs = [0.0; 16];
	uvs[8..].copy_from_slice(&[0.0, 0.0, 1.0, 0.0, 1.0, 0.25, 0.0, 0.25]);
	let run = |slot, start, cull| Run {
		slot,
		start,
		count: 1,
		cull,
	};
	let skin = Skin {
		positions: &[0.0; 24],
		normals: &[0.0; 24],
		uvs: &uvs,
		bones: &[1, 1, 1, 1, 0, 0, 0, 0],
		runs: &[run(0, 0, true), run(1, 1, false)],
		transforms: &[moved, STILL].concat(),
		offsets: &[0.0, offset],
	};
	faces(&skin, &[(1, model)]).unwrap()
}

#[test]
fn faces_ride_their_bones_and_stay_in_their_texture_frame() {
	let faces = scene(&model(PLATE, r#"{"texture_size":[16,16]}"#).unwrap(), 0.5);
	assert_eq!(faces.len(), 2);
	assert_eq!((faces[0].slot, faces[0].corners[0]), (0, [0.0; 3]));
	assert_eq!(
		faces[1].corners[1],
		[84.0, 0.0, 0.0],
		"scaled, turned and moved"
	);
	assert_eq!(faces[1].normal, [0.0, 0.0, -4.0]);
	assert_eq!(faces[1].uvs[0], [0.0, 0.75]);
	let plain = scene(&model(PLATE, "{}").unwrap(), 0.0);
	assert_eq!(plain[1].uvs[0], [0.0, 1.0]);
}

#[test]
fn nearer_faces_hide_farther_ones_whatever_their_order() {
	let square = |z: f32, slot: u32| Face {
		corners: [
			[-1.0, -1.0, z],
			[1.0, -1.0, z],
			[1.0, 1.0, z],
			[-1.0, 1.0, z],
		],
		normal: [0.0, 0.0, 1.0],
		uvs: [[0.0, 1.0], [1.0, 1.0], [1.0, 0.0], [0.0, 0.0]],
		slot,
		cull: true,
	};
	let viewport = Viewport {
		view: &STILL,
		width: 8,
		height: 8,
		span: 8.0,
	};
	let texture = |rgba: &'static [u8]| {
		Some(Texture {
			width: 1,
			height: 1,
			rgba,
			tint: [255; 4],
		})
	};
	let textures = [
		texture(&[255, 0, 0, 255]),
		texture(&[0, 0, 255, 255]),
		texture(&[0, 255, 0, 128]),
	];
	let middle = |faces: &[Face]| {
		let image = draw(faces, &viewport, &textures);
		assert_eq!(image.len(), 8 * 8 * 4);
		<[u8; 4]>::try_from(&image[(4 * 8 + 4) * 4..][..4]).unwrap()
	};
	let (red, blue) = (square(-3.0, 0), square(-4.0, 1));
	for order in [[red.clone(), blue.clone()], [blue, red.clone()]] {
		let [r, _, b, a] = middle(&order);
		assert!(r > 200 && b == 0 && a == 255);
	}
	let [r, g, _, a] = middle(&[square(-2.0, 2), red.clone()]);
	assert!(
		r > 90 && g > 90 && a == 255,
		"glass tints what is behind it"
	);
	let [r, g, ..] = middle(&[square(-5.0, 2), red.clone()]);
	assert!(r > 200 && g == 0, "and is hidden behind it");
	let mut back = red;
	back.corners.reverse();
	assert_eq!(middle(&[back.clone()]), [0; 4]);
	back.cull = false;
	assert_eq!(middle(&[back])[3], 255);
	assert_eq!(
		middle(&[square(1.0, 0)]),
		[0; 4],
		"nothing behind the camera is drawn"
	);
}
