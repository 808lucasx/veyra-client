//! A small depth-buffered painter that shades as plusrenderer's 2D build does.

use std::{
	num::NonZero,
	thread::{available_parallelism, scope},
};

use crate::{Face, apply};

const FOV_Y: f32 = 45.0;
const NEAR: f32 = 0.1;
/// In view space, so the light follows the camera.
const LIGHT: [f32; 3] = [-0.35, 0.8, 1.0];
const AMBIENT: f32 = 0.62;
const DIFFUSE: f32 = 0.38;
/// Depths this close count as the same, and the later face shows, as a cosmetic does over
/// the player.
const COPLANAR: f32 = 1e-5;
const MAX_THREADS: usize = 8;

pub struct Viewport<'a> {
	/// Model space to view space, looking down -Z.
	pub view: &'a [f32; 12],
	/// Of the image, in pixels.
	pub width: u32,
	pub height: u32,
	/// The height plusrenderer's field of view spans, in pixels, around the middle of the
	/// image.
	pub span: f32,
}

#[derive(Clone, Copy)]
pub struct Texture<'a> {
	pub width: u32,
	pub height: u32,
	/// Straight alpha.
	pub rgba: &'a [u8],
	/// Multiplied in, as RGBA. White changes nothing.
	pub tint: [u8; 4],
}

impl Texture<'_> {
	fn sample(&self, [u, v]: [f32; 2]) -> [f32; 4] {
		let pixel =
			|at: f32, size: u32| ((at * size as f32) as usize).min(size as usize - 1);
		let at = (pixel(v, self.height) * self.width as usize + pixel(u, self.width)) * 4;
		std::array::from_fn(|i| {
			f32::from(self.rgba[at + i]) * f32::from(self.tint[i]) / 65025.0
		})
	}
}

struct Projected {
	/// Pixels across and down, and one over the depth.
	points: [[f32; 3]; 4],
	uvs: [[f32; 2]; 4],
	shade: f32,
	slot: usize,
	depth: f32,
}

/// The faces as straight-alpha RGBA. Each face samples the texture at its slot.
pub fn draw(
	faces: &[Face],
	viewport: &Viewport,
	textures: &[Option<Texture>],
) -> Vec<u8> {
	let (width, height) = (viewport.width as usize, viewport.height as usize);
	if width == 0 || height == 0 {
		return Vec::new();
	}
	let texture = |face: &Projected| {
		let texture = textures.get(face.slot).copied().flatten()?;
		let bytes = texture.width as usize * texture.height as usize * 4;
		(bytes > 0 && texture.rgba.len() >= bytes).then_some(texture)
	};
	let faces: Vec<(Projected, Texture)> = faces
		.iter()
		.filter_map(|face| project(face, viewport))
		.filter_map(|face| texture(&face).map(|texture| (face, texture)))
		.collect();

	let mut image = vec![0; width * height * 4];
	let threads = available_parallelism()
		.map_or(1, NonZero::get)
		.min(MAX_THREADS);
	let rows = height.div_ceil(threads);
	scope(|scope| {
		for (index, band) in image.chunks_mut(rows * width * 4).enumerate() {
			let faces = &faces;
			scope.spawn(move || Canvas::new(width, index * rows, band).draw(faces));
		}
	});
	image
}

fn project(face: &Face, viewport: &Viewport) -> Option<Projected> {
	let corners = face.corners.map(|point| apply(viewport.view, point, 1.0));
	if corners.iter().any(|[.., z]| *z >= -NEAR) {
		return None;
	}
	let scale = viewport.span * 0.5 / (FOV_Y.to_radians() * 0.5).tan();
	let middle = [viewport.width as f32 * 0.5, viewport.height as f32 * 0.5];
	let points = corners.map(|[x, y, z]| {
		let near = -1.0 / z;
		[
			middle[0] + x * scale * near,
			middle[1] - y * scale * near,
			near,
		]
	});
	// a skin's corners run counterclockwise from outside, and y points down here
	let area: f32 = (0..4)
		.map(|i| (points[i], points[(i + 1) % 4]))
		.map(|(a, b)| a[0] * b[1] - b[0] * a[1])
		.sum();
	if face.cull && area >= 0.0 {
		return None;
	}
	let normal = unit(apply(viewport.view, face.normal, 0.0));
	let lit: f32 = normal.iter().zip(unit(LIGHT)).map(|(a, b)| a * b).sum();
	Some(Projected {
		points,
		uvs: face.uvs,
		shade: (AMBIENT + DIFFUSE * lit.max(0.0)).min(1.0),
		slot: face.slot as usize,
		depth: -corners.iter().map(|[.., z]| z).sum::<f32>() / 4.0,
	})
}

fn unit(v: [f32; 3]) -> [f32; 3] {
	let length = v.iter().map(|n| n * n).sum::<f32>().sqrt();
	if length > 0.0 {
		v.map(|n| n / length)
	} else {
		v
	}
}

/// Some rows of the image, which are drawn apart from the others.
struct Canvas<'a> {
	width: usize,
	top: usize,
	out: &'a mut [u8],
	color: Vec<[f32; 4]>,
	/// One over the depth of the nearest solid pixel, and 0 where there is none.
	depth: Vec<f32>,
}

impl<'a> Canvas<'a> {
	fn new(width: usize, top: usize, out: &'a mut [u8]) -> Self {
		let pixels = out.len() / 4;
		Self {
			width,
			top,
			out,
			color: vec![[0.0; 4]; pixels],
			depth: vec![0.0; pixels],
		}
	}

	fn draw(mut self, faces: &[(Projected, Texture)]) {
		let mut see_through: Vec<_> = faces
			.iter()
			.filter(|(face, texture)| self.quad(face, texture, false))
			.collect();
		// see-through pixels go over the solid ones, far to near
		see_through.sort_by(|(a, _), (b, _)| b.depth.total_cmp(&a.depth));
		for (face, texture) in see_through {
			self.quad(face, texture, true);
		}
		for (out, color) in self.out.as_chunks_mut::<4>().0.iter_mut().zip(&self.color) {
			*out = color.map(|value| (value * 255.0).round() as u8);
		}
	}

	fn quad(&mut self, face: &Projected, texture: &Texture, see_through: bool) -> bool {
		let first = self.triangle(face, [0, 1, 2], texture, see_through);
		self.triangle(face, [0, 2, 3], texture, see_through) || first
	}

	/// One half of a quad, whose corners start with the shared edge's first. Draws either its
	/// solid or its see-through pixels, and says whether it left any see-through ones out.
	fn triangle(
		&mut self,
		face: &Projected,
		corners: [usize; 3],
		texture: &Texture,
		see_through: bool,
	) -> bool {
		let [a, b, c] = corners.map(|i| face.points[i]);
		let area = edge(a, b, [c[0], c[1]]);
		if area.abs() < f32::EPSILON {
			return false;
		}
		let mut skipped = false;
		// the edge both halves share belongs to the first
		let second = corners[1] == 2;
		let range = |axis: usize, from: usize, to: usize| {
			let values = [a[axis], b[axis], c[axis]];
			let low = values.iter().copied().fold(f32::MAX, f32::min);
			let high = values.iter().copied().fold(f32::MIN, f32::max);
			let pixel = |value: f32| value.clamp(from as f32, to as f32) as usize;
			pixel(low.floor())..pixel(high.ceil())
		};
		for y in range(1, self.top, self.top + self.depth.len() / self.width) {
			for x in range(0, 0, self.width) {
				let at = [x as f32 + 0.5, y as f32 + 0.5];
				let weights =
					[edge(b, c, at), edge(c, a, at), edge(a, b, at)].map(|w| w / area);
				if weights.iter().any(|w| *w < 0.0) || (second && weights[2] == 0.0) {
					continue;
				}
				let near = weights[0] * a[2] + weights[1] * b[2] + weights[2] * c[2];
				let pixel = (y - self.top) * self.width + x;
				if near < self.depth[pixel] * (1.0 - COPLANAR) {
					continue;
				}
				// perspective-correct, since it is uv over depth that's linear on screen
				let uv = std::array::from_fn(|axis| {
					let part = |i: usize| {
						let corner = corners[i];
						weights[i] * face.points[corner][2] * face.uvs[corner][axis]
					};
					(part(0) + part(1) + part(2)) / near
				});
				let [r, g, b, alpha] = texture.sample(uv);
				if alpha <= 0.0 || (alpha < 1.0) != see_through {
					skipped |= alpha > 0.0;
					continue;
				}
				let source = [r, g, b].map(|channel| channel * face.shade);
				let under = self.color[pixel];
				let out = alpha + under[3] * (1.0 - alpha);
				let blend = |i: usize| {
					(source[i] * alpha + under[i] * under[3] * (1.0 - alpha)) / out
				};
				self.color[pixel] = [blend(0), blend(1), blend(2), out];
				if !see_through {
					self.depth[pixel] = near;
				}
			}
		}
		skipped
	}
}

fn edge(a: [f32; 3], b: [f32; 3], p: [f32; 2]) -> f32 {
	(b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0])
}
