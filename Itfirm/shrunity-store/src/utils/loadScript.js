const loading = {};

// Adds an outside script to the page once. A failed load can be tried again.
export function loadScript(src) {
  loading[src] ??= new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = src;
    script.async = true;
    script.onload = resolve;
    script.onerror = () => {
      delete loading[src];
      script.remove();
      reject(new Error(`${src} failed to load`));
    };
    document.head.appendChild(script);
  });
  return loading[src];
}
