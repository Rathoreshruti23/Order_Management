import { useEffect, useId, useState } from 'react';
import { Upload } from 'lucide-react';
import Field from './Field';
import SafeImage from './SafeImage';
import { isUploadedImage } from '../utils/images';
import { preparePhoto } from '../utils/photo';

// Choose a photo from this device, or paste a web address. onBusy says when a chosen photo is still being opened.
//   image: the saved or typed address; photo: a chosen photo that isn't uploaded yet, or null
export default function PhotoPicker({ image, photo, error, onImage, onPhoto, onBusy }) {
  const id = useId();
  const [preview, setPreview] = useState('');
  const [problem, setProblem] = useState('');
  const [busy, setBusyState] = useState(false);
  const setBusy = (value) => { setBusyState(value); onBusy(value); };

  useEffect(() => {
    if (!photo) return undefined;
    const url = URL.createObjectURL(photo);
    setPreview(url);
    return () => { setPreview(''); URL.revokeObjectURL(url); };
  }, [photo]);

  const choose = async (e) => {
    const file = e.target.files?.[0];
    e.target.value = ''; // so the same file can be chosen again
    if (!file) return;
    setProblem('');
    setBusy(true);
    try {
      onPhoto(await preparePhoto(file));
    } catch (err) {
      setProblem(err.message);
    } finally {
      setBusy(false);
    }
  };

  const shown = photo ? preview : image;
  const message = problem || error;

  return (
    <fieldset>
      <legend className="mb-2 text-sm font-medium">Photo</legend>
      <div className="flex items-start gap-4">
        <SafeImage key={shown} src={shown} alt={shown ? 'Preview' : 'No photo yet'} className="h-36 w-28 shrink-0 rounded-xl" />
        <div className="min-w-0 flex-1 space-y-4">
          <div>
            <input id={id} type="file" accept="image/jpeg,image/png,image/webp" onChange={choose} disabled={busy} aria-invalid={message ? 'true' : undefined} aria-describedby={`${id}-help`} className="peer sr-only" />
            <label htmlFor={id} className="btn btn-soft cursor-pointer peer-focus-visible:outline peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-blush-600"><Upload className="h-4 w-4" aria-hidden="true" />{busy ? 'Opening…' : shown ? 'Change photo' : 'Choose photo'}</label>
            <p id={`${id}-help`} role={message ? 'alert' : undefined} className={`mt-1.5 text-sm ${message ? 'text-red-700' : 'text-ink-mute'}`}>{message || 'JPEG, PNG or WebP. Tall photos (3:4) fit best.'}</p>
          </div>
          <Field label="Or paste an image address" type="url" name="image" maxLength={255} placeholder="https://…" value={photo || isUploadedImage(image) ? '' : image} onChange={(e) => { setProblem(''); onImage(e.target.value); }} />
        </div>
      </div>
    </fieldset>
  );
}
