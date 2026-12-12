import type { ClipExportAdapter } from './clip-export';

// The browser implementation is loaded through Metro's platform resolution.
// Native can supply a file renderer plus a MediaLibrary or sharing save callback.
export const exportAdapter: ClipExportAdapter | undefined = undefined;
