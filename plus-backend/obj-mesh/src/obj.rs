//! Reads a Wavefront OBJ as quads.

pub(crate) const MAX_QUADS: usize = 4096;
const MAX_VERTICES: usize = MAX_QUADS * 4;

/// In the file's own space, with V pointing down.
#[derive(Clone, Debug, PartialEq)]
pub(crate) struct Quad {
	pub(crate) corners: [[f32; 3]; 4],
	pub(crate) normals: [[f32; 3]; 4],
	pub(crate) uvs: [[f32; 2]; 4],
	/// Index of the `o` or `g` name it was listed under.
	pub(crate) object: usize,
}

#[derive(Debug, Default)]
pub(crate) struct Obj {
	pub(crate) quads: Vec<Quad>,
	pub(crate) objects: Vec<String>,
	points: Vec<[f32; 3]>,
	normals: Vec<[f32; 3]>,
	uvs: Vec<[f32; 2]>,
	object: usize,
}

/// Point, UV and normal, as indices.
type Corner = (usize, Option<usize>, Option<usize>);

impl Obj {
	pub(crate) fn parse(text: &str) -> Result<Self, String> {
		let mut obj = Self {
			objects: vec![String::new()],
			..Self::default()
		};
		for (index, raw) in text.lines().enumerate() {
			let line = raw.split('#').next().unwrap_or_default();
			let words: Vec<&str> = line.split_whitespace().collect();
			if let Some((kind, rest)) = words.split_first() {
				obj.statement(kind, rest)
					.map_err(|err| format!("line {}: {err}", index + 1))?;
			}
		}
		if obj.quads.is_empty() {
			return Err("it has no faces".into());
		}
		Ok(obj)
	}

	fn statement(&mut self, kind: &str, rest: &[&str]) -> Result<(), String> {
		match kind {
			"v" => self.points.push(numbers(rest)?),
			"vn" => self.normals.push(numbers(rest)?),
			"vt" => self.uvs.push(numbers(rest)?),
			"o" | "g" => {
				let name = rest.join(" ");
				let known = self.objects.iter().position(|object| *object == name);
				self.object = known.unwrap_or_else(|| {
					self.objects.push(name);
					self.objects.len() - 1
				});
			}
			"f" => {
				let corners: Vec<Corner> = rest
					.iter()
					.map(|word| self.corner(word))
					.collect::<Result<_, _>>()?;
				self.face(&corners)?;
			}
			_ => {}
		}
		if self.points.len() > MAX_VERTICES {
			return Err(format!("more than {MAX_VERTICES} vertices"));
		}
		Ok(())
	}

	fn face(&mut self, corners: &[Corner]) -> Result<(), String> {
		match *corners {
			[] | [_] | [_, _] => Err("a face needs three corners".into()),
			[a, b, c, d] => self.quad([a, b, c, d]),
			// a triangle is a quad whose last corner repeats
			_ => (1..corners.len() - 1).try_for_each(|i| {
				self.quad([corners[0], corners[i], corners[i + 1], corners[i + 1]])
			}),
		}
	}

	fn quad(&mut self, corners: [Corner; 4]) -> Result<(), String> {
		if self.quads.len() >= MAX_QUADS {
			return Err(format!("more than {MAX_QUADS} faces"));
		}
		let points = corners.map(|(point, ..)| self.points[point]);
		let flat = face_normal(points[0], points[1], points[2]);
		self.quads.push(Quad {
			corners: points,
			normals: corners.map(|(.., normal)| normal.map_or(flat, |i| self.normals[i])),
			uvs: corners.map(|(_, uv, _)| {
				uv.map_or([0.0; 2], |i| [self.uvs[i][0], 1.0 - self.uvs[i][1]])
			}),
			object: self.object,
		});
		Ok(())
	}

	fn corner(&self, word: &str) -> Result<Corner, String> {
		let parts: Vec<&str> = word.split('/').collect();
		if parts.len() > 3 {
			return Err(format!("bad corner {word}"));
		}
		let optional = |part: usize, count: usize| {
			let part = parts.get(part).filter(|part| !part.is_empty());
			part.map(|part| index(part, count)).transpose()
		};
		Ok((
			index(parts[0], self.points.len())?,
			optional(1, self.uvs.len())?,
			optional(2, self.normals.len())?,
		))
	}
}

/// Indices count from one, or back from the latest entry when negative.
fn index(word: &str, count: usize) -> Result<usize, String> {
	let value: i64 = word.parse().map_err(|_| format!("bad index {word}"))?;
	let index = if value < 0 {
		(count as i64).checked_add(value)
	} else {
		value.checked_sub(1)
	};
	index
		.and_then(|index| usize::try_from(index).ok())
		.filter(|index| *index < count)
		.ok_or_else(|| format!("index {word} is out of range"))
}

fn numbers<const N: usize>(words: &[&str]) -> Result<[f32; N], String> {
	let mut out = [0.0; N];
	for (i, out) in out.iter_mut().enumerate() {
		let number = words.get(i).and_then(|word| word.parse::<f32>().ok());
		*out = number.filter(|n| n.is_finite()).ok_or("bad number")?;
	}
	Ok(out)
}

fn face_normal(a: [f32; 3], b: [f32; 3], c: [f32; 3]) -> [f32; 3] {
	let u: [f32; 3] = std::array::from_fn(|i| b[i] - a[i]);
	let v: [f32; 3] = std::array::from_fn(|i| c[i] - a[i]);
	let normal = [
		u[1] * v[2] - u[2] * v[1],
		u[2] * v[0] - u[0] * v[2],
		u[0] * v[1] - u[1] * v[0],
	];
	let length = normal.iter().map(|n| n * n).sum::<f32>().sqrt();
	if length > 0.0 {
		normal.map(|n| n / length)
	} else {
		[0.0, 1.0, 0.0]
	}
}
