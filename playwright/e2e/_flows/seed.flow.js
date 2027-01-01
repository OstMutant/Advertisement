/* ── Header ──────────────────────────────────────────────────────────────────
 * Description: REST-based data-seeding helpers (via the external API, no browser needed) -- an API key
 *   for an account, generic authenticated POST, GET and write (with If-Match), and creators for users, taxons,
 *   advertisements and provider profiles, used to populate test data for the e2e specs and fixtures.
 * Usage: None -- a library only, required by spec files and ./_fixtures.js (see Input).
 * Uses: Playwright's APIRequestContext only.
 * Env: None.
 * Input: required by _fixtures.js and the specs that seed data over REST.
 * Outputs: exports issueApiKeyViaApi, postViaApi, getViaApi, writeViaApi, createProviderProfileViaApi, seedUsersViaApi,
 *   seedTaxonsViaApi, createTaxon, createAdvertisementViaApi, seedAdvertisementsViaApi.
 * Returns: N/A
 * ──────────────────────────────────────────────────────────────────────────── */

/**
 * Issues an API key for the given account via HTTP Basic (POST /api/api-keys), returning the raw
 * key -- domain-agnostic, reusable by any future REST-based seeding helper.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {Object} credentials
 * @param {string} credentials.email
 * @param {string} credentials.password
 * @param {string} [label] optional key label, shown in the account's API keys tab.
 * @returns {Promise<string>} the raw API key
 */
async function issueApiKeyViaApi(request, { email, password }, label) {
  const auth = Buffer.from(`${email}:${password}`).toString('base64');
  const response = await request.post('/api/api-keys', {
    headers: { Authorization: `Basic ${auth}` },
    data: label ? { label } : undefined,
  });
  if (!response.ok()) throw new Error(`issueApiKeyViaApi failed: ${response.status()} ${await response.text()}`);
  const { rawKey } = await response.json();
  return rawKey;
}

/**
 * Generic authenticated POST building block -- every domain-specific REST seeder builds on this
 * instead of repeating the Authorization header and response-check boilerplate.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string|null} apiKey pass null for a public endpoint.
 * @param {string} path
 * @param {Object} data
 * @returns {Promise<Object>} the parsed JSON response body
 */
async function postViaApi(request, apiKey, path, data) {
  const response = await request.post(path, {
    headers: apiKey ? { Authorization: `Bearer ${apiKey}` } : undefined,
    data,
  });
  if (!response.ok()) throw new Error(`POST ${path} failed: ${response.status()} ${await response.text()}`);
  return response.json();
}

/**
 * Generic authenticated GET building block; returns the response, so a caller can read the body and the ETag.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string|null} apiKey pass null for a public endpoint.
 * @param {string} path
 * @returns {Promise<import('@playwright/test').APIResponse>} the successful response
 */
async function getViaApi(request, apiKey, path) {
  const response = await request.get(path, { headers: apiKey ? { Authorization: `Bearer ${apiKey}` } : undefined });
  if (!response.ok()) throw new Error(`GET ${path} failed: ${response.status()} ${await response.text()}`);
  return response;
}

/**
 * Writes one resource: reads its current ETag with GET, then sends the method with If-Match set to that ETag.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string} apiKey the caller's raw API key.
 * @param {string} method upper-case HTTP method, such as 'PUT', 'PATCH' or 'DELETE'.
 * @param {string} path
 * @param {{data?: Object, headers?: Object}} [options] request body and extra headers.
 * @returns {Promise<import('@playwright/test').APIResponse>} the successful response
 */
async function writeViaApi(request, apiKey, method, path, { data, headers } = {}) {
  const current = await getViaApi(request, apiKey, path);
  const response = await request.fetch(path, {
    method,
    headers: { Authorization: `Bearer ${apiKey}`, 'If-Match': current.headers()['etag'], ...headers },
    data,
  });
  if (!response.ok()) throw new Error(`${method} ${path} failed: ${response.status()} ${await response.text()}`);
  return response;
}

/**
 * Creates one provider profile via POST /api/provider-profiles.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string} apiKey the owner's raw API key.
 * @param {Object} body the provider profile request body.
 * @returns {Promise<Object>} the parsed JSON response body
 */
async function createProviderProfileViaApi(request, apiKey, body) {
  return postViaApi(request, apiKey, '/api/provider-profiles', body);
}

/**
 * Registers many users sequentially via POST /api/users (public, no key needed) -- sequential
 * (not parallel) so each user's created_at strictly increases in input order, matching the old
 * serial UI-based seeding's ordering guarantee that filter/sort tests rely on.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {Array<{name: string, email: string, password: string}>} users
 * @returns {Promise<void>}
 */
async function seedUsersViaApi(request, users) {
  for (const u of users) {
    await postViaApi(request, null, '/api/users', u);
  }
}

/**
 * Creates many taxons (categories or cities) via POST /api/taxons, sequentially -- returns their
 * ids in the same order as the input array.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string} apiKey a privileged (admin/moderator) account's key.
 * @param {'CATEGORY'|'CITY'} type
 * @param {Array<{nameEn: string, descriptionEn: string, nameUk: string, descriptionUk: string}>} taxons
 * @returns {Promise<number[]>} taxon ids, one per input entry.
 */
async function seedTaxonsViaApi(request, apiKey, type, taxons) {
  const ids = [];
  for (const t of taxons) {
    const body = await postViaApi(request, apiKey, '/api/taxons', {
      type,
      translations: [
        { locale: 'en', name: t.nameEn, description: t.descriptionEn },
        { locale: 'uk', name: t.nameUk, description: t.descriptionUk },
      ],
    });
    ids.push(body.id);
  }
  return ids;
}

/**
 * Creates one category or city through the REST API; names carry the run id, a city name ends in a word so typing it into the city combo box matches only itself.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string} adminKey a privileged (admin/moderator) account's key.
 * @param {(prefix: string) => string} unique the unique-name fixture that appends the run id to a label.
 * @param {'CATEGORY'|'CITY'} type
 * @param {string} labelEn English label, before the run id is added.
 * @param {string} [labelUk] Ukrainian label; defaults to labelEn.
 * @returns {Promise<{id: number, name: string, nameEn: string, descriptionEn: string, nameUk: string, descriptionUk: string}>} the created taxon id and the names sent
 */
async function createTaxon(request, adminKey, unique, type, labelEn, labelUk = labelEn) {
  const suffix = type === 'CITY' ? ' city' : '';
  const taxon = { nameEn: `${unique(labelEn)}${suffix}`, descriptionEn: `${labelEn} description`, nameUk: `${unique(labelUk)}${suffix}`, descriptionUk: `${labelUk} опис` };
  const [id] = await seedTaxonsViaApi(request, adminKey, type, [taxon]);
  return { id, name: taxon.nameEn, ...taxon };
}

/**
 * Creates one advertisement via POST /api/advertisements, with adKind OFFER unless the fields set another.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string} apiKey the owner's raw API key.
 * @param {Object} fields the advertisement request fields.
 * @returns {Promise<Object>} the parsed JSON response body
 */
async function createAdvertisementViaApi(request, apiKey, fields) {
  return postViaApi(request, apiKey, '/api/advertisements', { adKind: 'OFFER', ...fields });
}

/**
 * Creates many advertisements sequentially via POST /api/advertisements -- sequential (not
 * parallel) so each ad's created_at strictly increases in input order, matching the old
 * serial UI-based seeding's ordering guarantee that filter/sort tests rely on.
 * @param {import('@playwright/test').APIRequestContext} request
 * @param {string} apiKey
 * @param {Array<{title: string, description: string, adKind: string, categoryId: number, cityTaxonId: number}>} ads
 * @returns {Promise<number[]>} advertisement ids, one per input entry.
 */
async function seedAdvertisementsViaApi(request, apiKey, ads) {
  const ids = [];
  for (const ad of ads) {
    ids.push((await createAdvertisementViaApi(request, apiKey, {
      title: ad.title,
      description: ad.description,
      adKind: ad.adKind,
      categoryIds: [ad.categoryId],
      cityTaxonId: ad.cityTaxonId,
    })).id);
  }
  return ids;
}

module.exports = {
  issueApiKeyViaApi, postViaApi, getViaApi, writeViaApi, createProviderProfileViaApi, seedUsersViaApi, seedTaxonsViaApi, createTaxon,
  createAdvertisementViaApi, seedAdvertisementsViaApi,
};
