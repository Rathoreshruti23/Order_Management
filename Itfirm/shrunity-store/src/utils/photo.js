const MAX_WIDTH = 1200;
const MAX_HEIGHT = 1600;

function open(file) {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file);
    const img = new Image();
    img.onload = () => { URL.revokeObjectURL(url); resolve(img); };
    img.onerror = () => { URL.revokeObjectURL(url); reject(new Error("We couldn't open that photo. Choose a JPEG, PNG or WebP.")); };
    img.src = url;
  });
}

// Turns the chosen file into a JPEG of a sensible size. This also turns sideways phone photos upright and
// leaves out hidden details, such as where the photo was taken.
export async function preparePhoto(file) {
  const img = await open(file);
  const scale = Math.min(1, MAX_WIDTH / img.naturalWidth, MAX_HEIGHT / img.naturalHeight);
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.round(img.naturalWidth * scale));
  canvas.height = Math.max(1, Math.round(img.naturalHeight * scale));
  const context = canvas.getContext('2d');
  context.fillStyle = '#fff'; // behind transparent pictures
  context.fillRect(0, 0, canvas.width, canvas.height);
  context.drawImage(img, 0, 0, canvas.width, canvas.height);
  const blob = await new Promise((resolve) => { canvas.toBlob(resolve, 'image/jpeg', 0.85); });
  if (!blob) throw new Error("We couldn't open that photo. Try a smaller one.");
  return blob;
}
