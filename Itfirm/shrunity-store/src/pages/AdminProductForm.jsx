import { useCallback, useEffect, useId, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Plus, X } from 'lucide-react';
import Field from '../components/Field';
import PhotoPicker from '../components/PhotoPicker';
import { ErrorState, PageLoader } from '../components/StateViews';
import { useToast } from '../context/ToastContext';
import { categories } from '../data/categories';
import { ALL_SIZES } from '../data/products';
import { adminProductService } from '../services/adminProductService';
import { getErrorMessage } from '../services/api';
import { isStockNumber, validateProduct } from '../utils/validators';

// "New Arrivals" is a tick box, not a category of its own.
const CATEGORIES = categories.filter((c) => c.slug !== 'new-arrivals');
let nextColorId = 1;
// Colours get their own id so their stock follows them when they're renamed.
const newColor = (name = '', hex = '#2A2226') => ({ id: nextColorId++, name, hex });
const cell = (size, colorId) => `${size}|${colorId}`;
const blankForm = () => ({
  name: '', category: '', price: '', salePrice: '', sizes: [], colors: [newColor('', '#E4829A')],
  image: '', description: '', tags: '', trending: false, isNew: true, stock: {}, tracked: false,
});

const toForm = (p) => {
  const colors = p.colors.map((c) => newColor(c.name, c.hex));
  const stock = {};
  p.stock?.forEach((s) => {
    const color = colors.find((c) => c.name === s.color);
    if (color) stock[cell(s.size, color.id)] = String(s.quantity);
  });
  return {
    ...p,
    colors,
    stock,
    tracked: Boolean(p.stock),
    price: String(p.price),
    salePrice: p.salePrice < p.price ? String(p.salePrice) : '',
    image: p.image || '',
    description: p.description || '',
    tags: p.tags.join(', '),
  };
};

// The size and colour combinations on offer, with the stock typed for each.
const stockCells = (f) => ALL_SIZES.filter((s) => f.sizes.includes(s))
  .flatMap((size) => f.colors.map((c) => ({ key: cell(size, c.id), size, color: c, value: (f.stock[cell(size, c.id)] ?? '').trim() })));

const toProduct = (f, initial) => ({
  name: f.name.trim(),
  category: f.category,
  price: Number(f.price),
  salePrice: f.salePrice.trim() ? Number(f.salePrice) : null,
  sizes: ALL_SIZES.filter((s) => f.sizes.includes(s)),
  colors: f.colors.map((c) => ({ name: c.name.trim(), hex: c.hex })),
  image: f.image.trim(),
  description: f.description.trim(),
  tags: f.tags.split(',').map((t) => t.trim()).filter(Boolean),
  trending: f.trending,
  isNew: f.isNew,
  // All left empty: the product stays untracked
  stock: stockCells(f).every((c) => !c.value) ? null : stockCells(f).map((c) => ({
    size: c.size,
    color: c.color.name.trim(),
    quantity: Number(c.value),
    previous: initial.stock[c.key] ? Number(initial.stock[c.key]) : null,
  })),
});

function ProductForm({ id, initial }) {
  const { push } = useToast();
  const navigate = useNavigate();
  const fieldId = useId();
  const [form, setForm] = useState(initial);
  const [errors, setErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [saving, setSaving] = useState(false);
  const [photo, setPhoto] = useState(null); // chosen but not uploaded yet
  const [openingPhoto, setOpeningPhoto] = useState(false); // saving now would leave the new photo out

  const set = (name, value) => setForm((f) => ({ ...f, [name]: value }));
  const bind = (name) => ({ name, value: form[name], error: errors[name], onChange: (e) => set(name, e.target.value) });
  const setColor = (index, change) => set('colors', form.colors.map((c, i) => (i === index ? { ...c, ...change } : c)));
  const changePhoto = (image, chosen) => {
    set('image', image);
    setPhoto(chosen);
    setErrors((found) => ({ ...found, image: '' }));
  };
  const toggleSize = (s) => set('sizes', form.sizes.includes(s) ? form.sizes.filter((x) => x !== s) : [...form.sizes, s]);

  const cells = stockCells(form);
  const sizes = ALL_SIZES.filter((s) => form.sizes.includes(s));

  const submit = async (e) => {
    e.preventDefault();
    const found = validateProduct({ ...form, photo, stockValues: cells.map((c) => c.value), stockRequired: !id || form.tracked });
    setErrors(found);
    setSubmitError('');
    if (Object.keys(found).length) {
      setSubmitError('Check the highlighted fields.');
      return;
    }
    setSaving(true);
    let image = form.image;
    if (photo) {
      try {
        image = await adminProductService.uploadPhoto(photo);
        // Uploaded: if saving the product fails, trying again won't send the photo again
        set('image', image);
        setPhoto(null);
      } catch (err) {
        setSubmitError(getErrorMessage(err, "We couldn't upload the photo. Please try again."));
        setSaving(false);
        return;
      }
    }
    try {
      const saved = await adminProductService.save(id, toProduct({ ...form, image }, initial));
      push(`${saved.name} ${id ? 'updated' : 'added to the store'}.`);
      navigate('/admin/products');
    } catch (err) {
      // Validation problems come back as { field: message }
      const data = err.response?.data;
      if (err.response?.status === 400 && data && !data.error) setErrors(data);
      setSubmitError(getErrorMessage(err, "We couldn't save the product. Check the fields and try again."));
    } finally {
      setSaving(false);
    }
  };

  const errorText = (name) => errors[name] && <p id={`${fieldId}-${name}-error`} className="mt-1.5 text-sm text-red-700">{errors[name]}</p>;
  const describe = (name) => (errors[name] ? { 'aria-invalid': 'true', 'aria-describedby': `${fieldId}-${name}-error` } : {});

  return (
    <form onSubmit={submit} noValidate className="mt-8 space-y-6 rounded-3xl bg-white p-6 sm:p-8">
      <Field label="Name" maxLength={100} {...bind('name')} />
      <div className="grid gap-4 sm:grid-cols-3">
        <div>
          <label htmlFor={`${fieldId}-category`} className="mb-1.5 block text-sm font-medium">Category</label>
          <select id={`${fieldId}-category`} name="category" value={form.category} onChange={(e) => set('category', e.target.value)} className={`field ${errors.category ? 'field-error' : ''}`} {...describe('category')}>
            <option value="">Choose…</option>
            {CATEGORIES.map((c) => <option key={c.slug} value={c.slug}>{c.name}</option>)}
          </select>
          {errorText('category')}
        </div>
        <Field label="Price (₹)" inputMode="numeric" {...bind('price')} />
        <Field label="Sale price (₹)" inputMode="numeric" hint="Leave empty if it's not on sale." {...bind('salePrice')} />
      </div>
      <div>
        <label htmlFor={`${fieldId}-description`} className="mb-1.5 block text-sm font-medium">Description</label>
        <textarea id={`${fieldId}-description`} name="description" rows={4} maxLength={1000} value={form.description} onChange={(e) => set('description', e.target.value)} className={`field ${errors.description ? 'field-error' : ''}`} {...describe('description')} />
        {errorText('description')}
      </div>
      <PhotoPicker image={form.image} photo={photo} error={errors.image} onPhoto={(chosen) => changePhoto(form.image, chosen)} onImage={(image) => changePhoto(image, null)} onBusy={setOpeningPhoto} />

      <fieldset>
        <legend className="mb-2 text-sm font-medium">Sizes</legend>
        <div className="flex flex-wrap gap-4">
          {ALL_SIZES.map((s) => (
            <label key={s} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={form.sizes.includes(s)} onChange={() => toggleSize(s)} className="h-4 w-4 accent-blush-600" />{s}</label>
          ))}
        </div>
        {errorText('sizes')}
      </fieldset>

      <fieldset>
        <legend className="mb-2 text-sm font-medium">Colours</legend>
        <ul className="space-y-3">
          {form.colors.map((c, i) => (
            <li key={c.id} className="flex items-center gap-3">
              <input type="color" value={c.hex} onChange={(e) => setColor(i, { hex: e.target.value })} aria-label={`Colour ${i + 1} shade`} className="h-11 w-14 shrink-0 cursor-pointer rounded-lg border border-ink/20 bg-white p-1" />
              <input type="text" value={c.name} maxLength={50} onChange={(e) => setColor(i, { name: e.target.value })} aria-label={`Colour ${i + 1} name`} placeholder="Name, like Rose" className={`field max-w-xs ${errors.colors && !c.name.trim() ? 'field-error' : ''}`} />
              {form.colors.length > 1 && (
                <button type="button" onClick={() => set('colors', form.colors.filter((_, j) => j !== i))} aria-label={`Remove colour ${i + 1}`} className="rounded-full p-2 text-ink-soft hover:text-red-700"><X className="h-4 w-4" /></button>
              )}
            </li>
          ))}
        </ul>
        {errorText('colors')}
        {form.colors.length < 20 && (
          <button type="button" onClick={() => set('colors', [...form.colors, newColor()])} className="btn btn-soft mt-3"><Plus className="h-4 w-4" aria-hidden="true" />Add colour</button>
        )}
      </fieldset>

      <fieldset>
        <legend className="text-sm font-medium">Stock</legend>
        <p className="mb-3 mt-1 text-sm text-ink-mute">
          {form.tracked || !id ? 'How many you have of each size and colour. Orders lower these numbers for you.' : "Stock isn't tracked for this product, so it never sells out. Fill in every box to start tracking it."}
        </p>
        {sizes.length === 0 ? (
          <p className="text-sm text-ink-soft">Choose sizes first.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="text-sm">
              <thead>
                <tr>
                  <th scope="col" className="pr-4 text-left font-medium">Size</th>
                  {form.colors.map((c, i) => <th key={c.id} scope="col" className="max-w-[8rem] truncate px-2 pb-2 text-left font-medium">{c.name.trim() || `Colour ${i + 1}`}</th>)}
                </tr>
              </thead>
              <tbody>
                {sizes.map((s) => (
                  <tr key={s}>
                    <th scope="row" className="pr-4 text-left font-medium">{s}</th>
                    {form.colors.map((c, i) => {
                      const key = cell(s, c.id);
                      const value = form.stock[key] ?? '';
                      return (
                        <td key={c.id} className="px-2 py-1.5">
                          <input type="text" inputMode="numeric" value={value} onChange={(e) => set('stock', { ...form.stock, [key]: e.target.value })} aria-label={`Stock for size ${s}, ${c.name.trim() || `colour ${i + 1}`}`} className={`field w-24 py-2 ${errors.stock && !isStockNumber(value) ? 'field-error' : ''}`} />
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {errorText('stock')}
      </fieldset>

      <Field label="Tags" hint="Separate with commas. Search and Luna use them: party, office, casual, wedding, vacation." {...bind('tags')} />
      <div className="flex flex-wrap gap-6 text-sm">
        <label className="flex items-center gap-2"><input type="checkbox" checked={form.trending} onChange={(e) => set('trending', e.target.checked)} className="h-4 w-4 accent-blush-600" />Show in Trending</label>
        <label className="flex items-center gap-2"><input type="checkbox" checked={form.isNew} onChange={(e) => set('isNew', e.target.checked)} className="h-4 w-4 accent-blush-600" />Show in New Arrivals</label>
      </div>

      {submitError && <p className="rounded-xl bg-red-50 p-3 text-sm text-red-900" role="alert">{submitError}</p>}
      <div className="flex flex-wrap gap-3">
        <button type="submit" disabled={saving || openingPhoto} className="btn btn-primary px-8 py-3">{saving ? 'Saving…' : id ? 'Save changes' : 'Add product'}</button>
        <Link to="/admin/products" className="btn btn-outline px-8 py-3">Cancel</Link>
      </div>
    </form>
  );
}

export default function AdminProductForm() {
  const { id } = useParams();
  const [state, setState] = useState({ form: null, error: '' });

  const load = useCallback(() => {
    if (!id) {
      setState({ form: blankForm(), error: '' });
      return undefined;
    }
    let cancelled = false;
    setState({ form: null, error: '' });
    adminProductService
      .get(id)
      .then((p) => !cancelled && setState({ form: toForm(p), error: '' }))
      .catch((err) => !cancelled && setState({ form: null, error: getErrorMessage(err, "We couldn't load this product.") }));
    return () => { cancelled = true; };
  }, [id]);

  useEffect(() => load(), [load]);

  return (
    <div className="container-page max-w-3xl py-10">
      <h1 className="section-title">{id ? 'Edit product' : 'Add product'}</h1>
      {state.error ? <div className="mt-8"><ErrorState message={state.error} onRetry={load} /></div> : state.form ? <ProductForm key={id || 'new'} id={id} initial={state.form} /> : <PageLoader label="Loading product…" />}
    </div>
  );
}
