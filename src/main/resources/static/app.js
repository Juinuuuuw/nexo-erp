document.body.style.visibility = 'hidden';
const $ = (selector) => document.querySelector(selector);
const money = (value) => new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' }).format(Number(value));
const number = (value) => new Intl.NumberFormat('pt-BR').format(Number(value));
const state = { user: null, group: null, groups: [], products: [], queryDone: false,
  cart: [], nfeFile: null, nfePreview: null, labelProduct: null, receipt: null, deleteId: null };

async function api(path, options = {}) {
  let response;
  try {
    response = await fetch('/api' + path, {
      headers: options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }, ...options
    });
  } catch { throw new Error('Não foi possível conectar ao servidor.'); }
  if (response.status === 401) { location.replace('/login.html'); throw new Error('Faça login para continuar.'); }
  if (!response.ok) {
    const body = await response.json().catch(() => ({}));
    throw new Error(body.erro || 'Não foi possível concluir a operação.');
  }
  return response.status === 204 ? null : response.json();
}

let toastTimer;
function toast(message, error = false) {
  const box = $('#toast');
  box.textContent = message;
  box.classList.toggle('error', error);
  box.classList.add('show');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => box.classList.remove('show'), 4000);
}

function node(tag, className, value) {
  const element = document.createElement(tag);
  if (className) element.className = className;
  if (value != null) element.textContent = value;
  return element;
}
function cell(row, value, className) { const td = node('td', className, value); row.append(td); return td; }
function button(label, className, action) {
  const element = node('button', className, label);
  element.type = 'button';
  if (action) element.addEventListener('click', action);
  return element;
}
function iconButton(symbol, label, className, action) {
  const element = button('', className, action);
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  const use = document.createElementNS('http://www.w3.org/2000/svg', 'use');
  use.setAttribute('href', `#${symbol}`); svg.append(use); element.append(svg);
  element.title = label; element.setAttribute('aria-label', label);
  return element;
}

function showView(view) {
  for (const element of document.querySelectorAll('.view')) element.classList.toggle('active', element.id === `view-${view}`);
  for (const element of document.querySelectorAll('.nav-item')) element.classList.toggle('active', element.dataset.view === view);
  $('#breadcrumbCurrent').textContent = { overview: 'Visão geral', products: 'Produtos', query: 'Consultas',
    entry: 'Entrada por NF-e', invoices: 'Notas fiscais', sales: 'PDV', history: 'Movimentações', users: 'Grupos e pessoas' }[view];
  $('#sidebar').classList.remove('open');
  window.scrollTo(0, 0);
  if (view === 'history') loadHistory();
  if (view === 'invoices') loadInvoices();
  if (view === 'users' && state.user.papel === 'ADMIN') loadUsers();
  if (view === 'sales') renderPdvSearch();
}

async function bootstrap() {
  state.user = await api('/auth/me');
  state.group = await api('/auth/grupo-atual');
  state.groups = await api('/auth/grupos');
  $('#userName').textContent = state.user.nome;
  $('#userRole').textContent = state.user.papel === 'ADMIN' ? 'Administrador' : 'Operador';
  $('#userAvatar').textContent = state.user.nome.charAt(0).toUpperCase();
  for (const element of document.querySelectorAll('.admin-only')) element.hidden = state.user.papel !== 'ADMIN';
  renderGroups();
  document.body.style.visibility = '';
  await refresh();
}

function renderGroups() {
  const select = $('#groupSelect');
  const userSelect = $('#newUserGroup');
  select.replaceChildren(); userSelect.replaceChildren();
  for (const group of state.groups) {
    const option = node('option', '', group.nome); option.value = group.id; select.append(option);
    const userOption = node('option', '', group.nome); userOption.value = group.id; userSelect.append(userOption);
  }
  select.value = state.group.id;
  select.disabled = state.user.papel !== 'ADMIN';
  userSelect.value = state.group.id;
  const list = $('#groupList'); list.replaceChildren();
  for (const group of state.groups) {
    const chip = node('span', 'group-chip', group.nome);
    if (group.id === state.group.id) chip.classList.add('active');
    list.append(chip);
  }
}

async function refresh() {
  const [products, summary] = await Promise.all([api('/produtos'), api('/produtos/resumo')]);
  state.products = products;
  $('#statProducts').textContent = number(summary.totalProdutos);
  $('#statUnits').textContent = number(summary.unidadesEmEstoque);
  $('#statLow').textContent = number(summary.abaixoDoMinimo);
  $('#statValue').textContent = money(summary.valorTotal);
  renderProducts();
  renderPdvSearch();
  renderCart();
  await loadInvoices();
  if (state.queryDone) await runQuery();
  if ($('#view-history')?.classList.contains('active')) await loadHistory();
}

function productCell(row, product) {
  const td = node('td');
  const wrap = node('div', 'product-cell');
  const avatar = node('div', 'product-avatar', product.nome.charAt(0).toUpperCase());
  const details = node('div');
  details.append(node('div', 'product-name', product.nome), node('div', 'product-sku', product.sku));
  wrap.append(avatar, details); td.append(wrap); row.append(td);
}
function statusCell(row, product) {
  const td = node('td');
  const status = product.quantidade === 0 ? ['Esgotado', 'out'] :
    product.quantidade <= product.minimo ? ['Estoque baixo', 'low'] : ['Disponível', 'ok'];
  td.append(node('span', `status ${status[1]}`, status[0])); row.append(td);
}

function renderRows(selector, products, mode) {
  const body = $(selector); body.replaceChildren();
  for (const product of products) {
    const row = node('tr'); row.dataset.productId = product.id;
    if (mode === 'products') cell(row, '#' + product.id, 'product-id');
    productCell(row, product);
    cell(row, product.categoria);
    cell(row, `${number(product.quantidade)} ${product.unidade}`, 'qty');
    cell(row, mode === 'query' ? number(product.minimo) : money(product.preco));
    statusCell(row, product);
    if (mode === 'products') {
      const actions = cell(row, '', 'actions');
      actions.append(
        iconButton('i-barcode', 'Gerar e imprimir etiqueta', 'row-action', () => openLabel(product)),
        iconButton('i-edit', 'Editar produto', 'row-action', () => openProduct(product)),
        iconButton('i-trash', 'Excluir produto', 'row-action delete', () => openDelete(product))
      );
    }
    body.append(row);
  }
}

function renderProducts() {
  const search = $('#searchInput').value.trim().toLocaleLowerCase('pt-BR');
  const filtered = state.products.filter((product) =>
    [product.nome, product.sku, product.categoria, String(product.id), `NX-${state.group.id}-${product.id}`]
      .some((value) => value.toLocaleLowerCase('pt-BR').includes(search)));
  renderRows('#productRows', filtered, 'products');
  renderRows('#recentRows', state.products.slice(0, 5), 'recent');
  $('#productCount').textContent = `${filtered.length} ${filtered.length === 1 ? 'produto encontrado' : 'produtos encontrados'}`;
  $('#productsEmpty').hidden = filtered.length > 0;
  $('#recentEmpty').hidden = state.products.length > 0;
  $('#productsEmptyTitle').textContent = search ? 'Nenhum resultado encontrado' : 'Nenhum produto por aqui';
  $('#productsEmptyText').textContent = search ? 'Tente outro nome, ID, SKU ou categoria.' : 'Cadastre um produto para começar.';
}

function openProduct(product = null) {
  $('#productForm').reset();
  $('#productId').value = product?.id ?? '';
  $('#modalTitle').textContent = product ? `Editar produto #${product.id}` : 'Novo produto';
  $('#saveButton').textContent = product ? 'Salvar alterações' : 'Salvar produto';
  $('#fieldUnit').value = product?.unidade ?? 'UN';
  if (product) {
    $('#fieldName').value = product.nome; $('#fieldSku').value = product.sku;
    $('#fieldCategory').value = product.categoria; $('#fieldPrice').value = product.preco;
    $('#fieldQuantity').value = product.quantidade; $('#fieldMin').value = product.minimo;
  }
  $('#productDialog').showModal(); $('#fieldName').focus();
}

async function saveProduct(event) {
  event.preventDefault();
  if (!$('#productForm').reportValidity()) return;
  const id = $('#productId').value;
  const data = { nome: $('#fieldName').value.trim(), sku: $('#fieldSku').value.trim(),
    categoria: $('#fieldCategory').value.trim(), preco: Number($('#fieldPrice').value),
    quantidade: Number($('#fieldQuantity').value), minimo: Number($('#fieldMin').value),
    unidade: $('#fieldUnit').value.trim().toUpperCase() };
  const save = $('#saveButton'); save.disabled = true;
  try {
    await api(id ? `/produtos/${id}` : '/produtos', { method: id ? 'PUT' : 'POST', body: JSON.stringify(data) });
    $('#productDialog').close(); await refresh();
    toast(id ? 'Produto atualizado.' : 'Produto cadastrado. O ID foi gerado automaticamente.');
  } catch (error) { toast(error.message, true); }
  finally { save.disabled = false; }
}

function openDelete(product) {
  state.deleteId = product.id;
  $('#deleteText').textContent = `“${product.nome}” será removido permanentemente do grupo ${state.group.nome}.`;
  $('#deleteDialog').showModal();
}
async function confirmDelete() {
  if (!state.deleteId) return;
  try {
    await api(`/produtos/${state.deleteId}`, { method: 'DELETE' });
    state.deleteId = null; $('#deleteDialog').close(); await refresh(); toast('Produto excluído.');
  } catch (error) { toast(error.message, true); }
}

async function runQuery(event) {
  event?.preventDefault();
  if (!$('#queryForm').reportValidity()) return;
  const limit = Number($('#queryLimit').value);
  if (!Number.isInteger(limit) || limit < 0) return toast('Informe um limite inteiro e positivo.', true);
  try {
    const results = await api(`/produtos/estoque-baixo?limite=${encodeURIComponent(limit)}`);
    state.queryDone = true;
    renderRows('#queryRows', results, 'query');
    $('#queryEmpty').hidden = results.length > 0;
    $('#queryEmpty h3').textContent = 'Nenhum produto encontrado';
    $('#queryEmpty p').textContent = `Nenhum produto tem ${limit} unidades ou menos.`;
    $('#queryResultCount').textContent = `${results.length} produtos com até ${limit} unidades.`;
  } catch (error) { toast(error.message, true); }
}

async function loadHistory() {
  try {
    const movements = await api('/movimentacoes');
    const body = $('#historyRows'); body.replaceChildren();
    for (const item of movements) {
      const row = node('tr'); cell(row, item.produtoNome);
      cell(row, item.tipo === 'ENTRADA' ? 'Entrada' : 'Saída', item.tipo === 'ENTRADA' ? 'history-type entrada' : 'history-type saida');
      cell(row, item.origem === 'NFE' ? 'NF-e' : item.origem); cell(row, item.referencia);
      cell(row, `${item.tipo === 'ENTRADA' ? '+' : '−'}${number(item.quantidade)}`);
      cell(row, new Date(item.criadaEm).toLocaleString('pt-BR')); body.append(row);
    }
    $('#historyEmpty').hidden = movements.length > 0;
  } catch (error) { toast(error.message, true); }
}

async function loadInvoices() {
  try {
    const invoices = await api('/nfe');
    const body = $('#invoiceRows'); body.replaceChildren();
    for (const item of invoices) {
      const row = node('tr');
      const nfeCell = node('td');
      const wrap = node('div', 'product-cell');
      wrap.append(node('div', 'product-avatar', 'NF'));
      const details = node('div');
      details.append(node('div', 'product-name', `NF-e #${item.numero}`), node('div', 'product-sku', item.chave));
      wrap.append(details); nfeCell.append(wrap); row.append(nfeCell);

      cell(row, item.fornecedor, 'qty');

      const prodCell = node('td');
      const chips = node('div', 'invoice-chips');
      if (item.produtos && item.produtos.length) {
        for (const p of item.produtos) chips.append(node('span', 'invoice-chip', p));
      } else {
        chips.append(node('span', 'invoice-chip', `${item.itens} itens`));
      }
      prodCell.append(chips); row.append(prodCell);

      cell(row, `${number(item.itens)} ${item.itens === 1 ? 'item' : 'itens'}`);
      const unitsTd = node('td');
      unitsTd.append(node('span', 'history-type entrada', `+${number(item.unidades)} un.`));
      row.append(unitsTd);
      cell(row, new Date(item.importadaEm).toLocaleString('pt-BR'));
      body.append(row);
    }
    $('#invoicesEmpty').hidden = invoices.length > 0;
  } catch (error) { toast(error.message, true); }
}

function barcodeText(product) { return `NX-${state.group.id}-${product.id}`; }
function openLabel(product) {
  state.labelProduct = product;
  $('#labelProductName').textContent = `${product.nome} · ${product.unidade}`;
  $('#labelPreviewName').textContent = product.nome;
  $('#labelBarcode').src = `/api/produtos/${product.id}/codigo-barras`;
  $('#labelCode').textContent = barcodeText(product);
  $('#labelSku').textContent = `ID #${product.id} · SKU ${product.sku}`;
  $('#labelQuantity').value = 1;
  $('#labelDialog').showModal();
}

function printWindow(title, build) {
  const windowRef = window.open('', '_blank', 'width=800,height=700');
  if (!windowRef) return toast('Permita pop-ups para imprimir.', true);
  const doc = windowRef.document;
  doc.title = title;
  const style = doc.createElement('style');
  style.textContent = `@page{size:A4;margin:12mm}body{font:12px Arial,sans-serif;color:#111;margin:0}.label-sheet{display:grid;grid-template-columns:repeat(3,1fr);gap:4mm}.print-label{height:32mm;border:1px dashed #ccc;padding:3mm;display:flex;flex-direction:column;justify-content:center;align-items:center;break-inside:avoid;text-align:center}.print-label strong{font-size:11px}.print-label img{width:55mm;height:13mm;object-fit:fill}.print-label span{font-size:9px;letter-spacing:1px}.print-label small{font-size:8px}.receipt-print{width:70mm;margin:auto;font-size:11px}.receipt-print h1{font-size:18px;text-align:center}.receipt-print hr{border:0;border-top:1px dashed #555;margin:10px 0}.receipt-line{display:flex;justify-content:space-between;gap:10px;margin:7px 0}.receipt-line.total{font-weight:bold;font-size:15px}`;
  doc.head.append(style);
  build(doc);
  let printed = false;
  const print = () => {
    if (printed) return;
    printed = true;
    Promise.all([...doc.images].map((img) => img.complete ? Promise.resolve() :
      new Promise((resolve) => { img.onload = resolve; img.onerror = resolve; })))
      .then(() => windowRef.print());
  };
  windowRef.onload = print;
  if (doc.readyState === 'complete') print();
}

function printLabels() {
  const product = state.labelProduct;
  const qty = Number($('#labelQuantity').value);
  if (!product || !Number.isInteger(qty) || qty < 1 || qty > 100)
    return toast('Escolha de 1 a 100 etiquetas.', true);
  printWindow('Etiquetas · ' + product.nome, (doc) => {
    const sheet = node('div', 'label-sheet');
    for (let i = 0; i < qty; i++) {
      const label = node('div', 'print-label');
      const image = doc.createElement('img'); image.src = `/api/produtos/${product.id}/codigo-barras`;
      label.append(node('strong', '', product.nome), image,
        node('span', '', barcodeText(product)), node('small', '', `ID #${product.id} · SKU ${product.sku}`));
      sheet.append(label);
    }
    doc.body.append(sheet);
  });
}

async function loadUsers() {
  try {
    const users = await api('/auth/usuarios');
    const list = $('#usersList'); list.replaceChildren();
    for (const user of users) {
      const row = node('div', 'user-row');
      const main = node('div', 'user-row-main');
      main.append(node('strong', '', user.nome), node('small', '', `${user.email} · ${state.groups.find((g) => g.id === user.grupoId)?.nome ?? 'Grupo'}`));
      row.append(node('div', 'user-avatar', user.nome.charAt(0).toUpperCase()), main,
        node('span', 'user-badge', user.papel));
      list.append(row);
    }
  } catch (error) { toast(error.message, true); }
}

async function createUser(event) {
  event.preventDefault(); if (!$('#userForm').reportValidity()) return;
  try {
    await api('/auth/usuarios', { method: 'POST', body: JSON.stringify({
      nome: $('#newUserName').value.trim(), email: $('#newUserEmail').value.trim(),
      senha: $('#newUserPassword').value, papel: $('#newUserRole').value,
      grupoId: Number($('#newUserGroup').value)
    }) });
    $('#userForm').reset(); await loadUsers(); toast('Conta criada.');
  } catch (error) { toast(error.message, true); }
}

async function createGroup(event) {
  event.preventDefault(); if (!$('#groupForm').reportValidity()) return;
  try {
    const group = await api('/auth/grupos', { method: 'POST',
      body: JSON.stringify({ nome: $('#newGroupName').value.trim() }) });
    state.groups.push(group); renderGroups(); $('#groupForm').reset();
    toast('Grupo criado. Selecione-o no topo para trabalhar nele.');
  } catch (error) { toast(error.message, true); }
}

async function switchGroup() {
  const id = Number($('#groupSelect').value);
  if (id === state.group.id) return;
  try {
    state.group = await api('/auth/grupo-ativo', { method: 'POST', body: JSON.stringify({ grupoId: id }) });
    state.cart = []; state.nfePreview = null; state.nfeFile = null; state.queryDone = false;
    $('#nfeReview').hidden = true; $('#importResult').hidden = true;
    $('#queryRows').replaceChildren(); $('#queryEmpty').hidden = false;
    $('#queryResultCount').textContent = 'Informe um limite e clique em consultar.';
    renderGroups(); await refresh();
    toast(`Grupo “${state.group.nome}” selecionado.`);
  } catch (error) { $('#groupSelect').value = state.group.id; toast(error.message, true); }
}

function renderPdvSearch() {
  const list = $('#pdvResults'); list.replaceChildren();
  const search = $('#pdvSearch').value.trim().toLocaleLowerCase('pt-BR');
  if (!search) {
    list.append(node('div', 'pdv-hint', 'Digite para buscar ou use o código da etiqueta.'));
    return;
  }
  const results = state.products.filter((p) => p.quantidade > 0 &&
    [p.nome, p.sku, String(p.id), barcodeText(p)].some((v) => v.toLocaleLowerCase('pt-BR').includes(search))).slice(0, 8);
  if (!results.length) { list.append(node('div', 'pdv-hint', 'Nenhum produto disponível.')); return; }
  for (const product of results) {
    const row = button('', 'pdv-result', () => addToCart(product));
    const info = node('span');
    info.append(node('strong', '', product.nome), node('small', '', `#${product.id} · ${product.sku} · ${product.quantidade} ${product.unidade} disponíveis`));
    row.append(node('span', 'product-avatar', product.nome.charAt(0).toUpperCase()), info,
      node('b', '', money(product.preco)));
    list.append(row);
  }
}

function addToCart(product) {
  const existing = state.cart.find((item) => item.produtoId === product.id);
  if ((existing?.quantidade ?? 0) >= product.quantidade)
    return toast('Não há mais unidades disponíveis.', true);
  if (existing) existing.quantidade++;
  else state.cart.push({ produtoId: product.id, quantidade: 1 });
  $('#pdvSearch').value = ''; $('#pdvSearch').focus();
  renderPdvSearch(); renderCart();
}

function cartSubtotal() {
  return state.cart.reduce((sum, item) => {
    const product = state.products.find((p) => p.id === item.produtoId);
    return sum + (product ? Number(product.preco) * item.quantidade : 0);
  }, 0);
}

function renderCart() {
  const list = $('#cartList'); list.replaceChildren();
  if (!state.cart.length) list.append(node('div', 'cart-empty', 'O carrinho está vazio.'));
  for (const item of state.cart) {
    const product = state.products.find((p) => p.id === item.produtoId);
    if (!product) continue;
    const row = node('div', 'cart-row');
    const info = node('div', 'cart-row-main');
    info.append(node('strong', '', product.nome), node('small', '', `${money(product.preco)} / ${product.unidade} · SKU ${product.sku}`));
    const controls = node('div', 'cart-controls');
    controls.append(
      button('−', '', () => { item.quantidade--; if (item.quantidade <= 0) state.cart.splice(state.cart.indexOf(item), 1); renderCart(); }),
      node('span', '', number(item.quantidade)),
      button('+', '', () => { if (item.quantidade >= product.quantidade) return toast('Estoque insuficiente.', true); item.quantidade++; renderCart(); })
    );
    row.append(node('div', 'cart-bubble', product.nome.charAt(0).toUpperCase()), info,
      controls, node('span', 'cart-row-price', money(Number(product.preco) * item.quantidade)),
      button('×', 'cart-remove', () => { state.cart.splice(state.cart.indexOf(item), 1); renderCart(); }));
    list.append(row);
  }
  updateTotals();
}

function updateTotals() {
  const subtotal = cartSubtotal();
  const discount = Math.max(0, Number($('#saleDiscount').value) || 0);
  const total = Math.max(0, subtotal - discount);
  const cash = $('#salePayment').value === 'DINHEIRO';
  const received = Number($('#saleReceived').value) || 0;
  $('#cartTotal').textContent = money(subtotal);
  $('#checkoutSubtotal').textContent = money(subtotal);
  $('#checkoutDiscount').textContent = `− ${money(discount)}`;
  $('#checkoutTotal').textContent = money(total);
  $('#receivedLabel').hidden = !cash;
  $('#changeRow').hidden = !cash;
  $('#checkoutChange').textContent = money(Math.max(0, received - total));
}

function receiptLine(label, value, extraClass = '') {
  const row = node('div', `receipt-line ${extraClass}`);
  row.append(node('span', '', label), node('span', '', value));
  return row;
}

function renderReceipt(result, items) {
  const receipt = $('#receiptContent'); receipt.replaceChildren();
  receipt.append(node('h3', '', 'nexo.'), node('p', '', `Grupo: ${state.group.nome} · Venda #${result.id}`),
    node('p', '', new Date().toLocaleString('pt-BR')), node('hr'));
  for (const item of items) {
    const product = state.products.find((p) => p.id === item.produtoId);
    receipt.append(receiptLine(`${product?.nome ?? 'Produto'} × ${item.quantidade}`,
      money(Number(product?.preco ?? 0) * item.quantidade)));
  }
  receipt.append(node('hr'), receiptLine('Subtotal', money(result.subtotal)),
    receiptLine('Desconto', `− ${money(result.desconto)}`),
    receiptLine('Total', money(result.total), 'total'),
    receiptLine('Pagamento', { DINHEIRO: 'Dinheiro', PIX: 'Pix', CARTAO: 'Cartão' }[result.pagamento]));
  if (result.pagamento === 'DINHEIRO') receipt.append(receiptLine('Troco', money(result.troco)));
  state.receipt = result;
  $('#receiptDialog').showModal();
}

async function finishSale() {
  if (!state.cart.length) return toast('Adicione produtos ao carrinho.', true);
  const discount = Number($('#saleDiscount').value) || 0;
  const subtotal = cartSubtotal();
  if (discount < 0 || discount > subtotal) return toast('O desconto não pode ultrapassar o subtotal.', true);
  const payment = $('#salePayment').value;
  const received = payment === 'DINHEIRO' ? Number($('#saleReceived').value) : null;
  if (payment === 'DINHEIRO' && (!Number.isFinite(received) || received < subtotal - discount))
    return toast('Informe o valor recebido para calcular o troco.', true);
  const itemCopy = state.cart.map((item) => ({ ...item }));
  const action = $('#finishSale'); action.disabled = true; action.textContent = 'Finalizando...';
  try {
    const result = await api('/vendas', { method: 'POST', body: JSON.stringify({
      pagamento: payment, desconto: discount, recebido: received, itens: itemCopy
    }) });
    renderReceipt(result, itemCopy);
    state.cart = []; $('#saleDiscount').value = 0; $('#saleReceived').value = '';
    await refresh(); toast(`Venda #${result.id} concluída; estoque atualizado.`);
  } catch (error) { toast(error.message, true); }
  finally { action.disabled = false; action.textContent = 'Confirmar venda →'; }
}

function nfeItemCard(item) {
  const card = node('article', 'nfe-item');
  card.dataset.index = item.indice;
  const head = node('div', 'nfe-item-head');
  const title = node('div');
  title.append(node('span', 'nfe-item-number', `ITEM ${String(item.indice + 1).padStart(2, '0')}`),
    node('h3', '', item.nome),
    node('small', '', `Código da nota: ${item.sku} · ${item.quantidade} ${item.unidadeNota} · ${money(item.preco)} / ${item.unidadeNota}`));
  head.append(title, node('span', 'nfe-item-badge', 'A revisar'));
  const fields = node('div', 'nfe-item-fields');
  const targetLabel = node('label', '', 'Associar a produto');
  const select = node('select', 'nfe-target');
  const newOption = node('option', '', 'Usar código da nota / criar produto'); newOption.value = ''; select.append(newOption);
  for (const product of state.products) {
    const option = node('option', '', `#${product.id} · ${product.nome} (${product.sku})`);
    option.value = product.id; select.append(option);
  }
  select.value = item.produtoSugeridoId ?? '';
  targetLabel.append(select);
  const unitLabel = node('label', '', 'Unidade de venda');
  const unitInput = node('input', 'nfe-unit');
  unitInput.maxLength = 12; unitInput.required = true;
  unitLabel.append(unitInput);
  const factorLabel = node('label', '', `Unidades de venda por ${item.unidadeNota}`);
  const factorInput = node('input', 'nfe-factor');
  factorInput.type = 'number'; factorInput.min = '0.0001'; factorInput.step = 'any'; factorInput.value = '1';
  factorLabel.append(factorInput);
  const total = node('div', 'nfe-conversion');
  fields.append(targetLabel, unitLabel, factorLabel, total);
  card.append(head, fields);
  function update() {
    const product = state.products.find((p) => String(p.id) === select.value);
    unitInput.disabled = !!product;
    unitInput.value = product?.unidade ?? item.unidadeNota;
    const converted = Number(item.quantidade) * Number(factorInput.value);
    total.textContent = Number.isInteger(converted) && converted > 0
      ? `${number(converted)} ${unitInput.value} entrarão no estoque` +
        (product ? '' : ` · preço inicial estimado: ${money(Number(item.preco) / Number(factorInput.value))} / ${unitInput.value}`)
      : 'A conversão deve resultar em unidades inteiras.';
  }
  select.addEventListener('change', update);
  factorInput.addEventListener('input', update);
  unitInput.addEventListener('input', update);
  update();
  return card;
}

function renderNfePreview(preview) {
  $('#nfeReviewTitle').textContent = `NF-e ${preview.numero} · ${preview.fornecedor}`;
  $('#nfeReviewSubtitle').textContent = 'Escolha o produto de destino e a conversão da quantidade para cada item.';
  $('#nfeReviewCount').textContent = `${preview.itens.length} ${preview.itens.length === 1 ? 'item' : 'itens'}`;
  const list = $('#nfeItems'); list.replaceChildren();
  for (const item of preview.itens) list.append(nfeItemCard(item));
  $('#nfeReview').hidden = false;
  $('#nfeReview').scrollIntoView({ behavior: 'smooth', block: 'start' });
}

function importOptions() {
  return state.nfePreview.itens.map((item) => {
    const card = document.querySelector(`.nfe-item[data-index="${item.indice}"]`);
    const productId = card.querySelector('.nfe-target').value;
    const unit = card.querySelector('.nfe-unit').value.trim().toUpperCase();
    const factor = Number(card.querySelector('.nfe-factor').value);
    const converted = Number(item.quantidade) * factor;
    if (!unit || !Number.isFinite(factor) || factor <= 0 || !Number.isInteger(converted) || converted <= 0)
      throw new Error(`Revise a unidade e a conversão do item ${item.indice + 1}.`);
    return { indice: item.indice, produtoId: productId ? Number(productId) : null,
      unidadeVenda: unit, fator: factor };
  });
}

async function animateIntoProducts(ids) {
  const cards = [...document.querySelectorAll('.nfe-item')];
  const target = window.innerWidth <= 760 ? $('#menuButton') : document.querySelector('.nav-item[data-view="products"]');
  if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    const targetRect = target.getBoundingClientRect();
    await Promise.all(cards.map((card, index) => {
      const rect = card.getBoundingClientRect();
      const clone = card.cloneNode(true);
      Object.assign(clone.style, { position: 'fixed', left: rect.left + 'px', top: rect.top + 'px',
        width: rect.width + 'px', height: rect.height + 'px', margin: 0,
        zIndex: 50, pointerEvents: 'none' });
      document.body.append(clone);
      card.style.opacity = '0';
      const dx = targetRect.left + targetRect.width / 2 - rect.left - rect.width / 2;
      const dy = targetRect.top + targetRect.height / 2 - rect.top - rect.height / 2;
      const anim = clone.animate([
        { transform: 'translate(0,0) scale(1)', opacity: 1, offset: 0 },
        { transform: 'translate(0,-15px) scale(1.03)', opacity: 1, offset: .22 },
        { transform: `translate(${dx}px,${dy}px) scale(.08)`, opacity: .2, offset: 1 }
      ], { duration: 650, delay: index * 90, easing: 'cubic-bezier(.25,.8,.2,1)', fill: 'forwards' });
      return anim.finished.finally(() => clone.remove());
    }));
  }
  $('#nfeReview').hidden = true;
  for (const card of cards) card.style.opacity = '';
  await refresh();
  showView('products');
  for (const id of ids) {
    const row = document.querySelector(`#productRows tr[data-product-id="${id}"]`);
    if (row) { row.classList.add('stock-pop'); setTimeout(() => row.classList.remove('stock-pop'), 1100); }
  }
}

const nfeInput = $('#nfeFile');
nfeInput.addEventListener('change', () => { $('#fileLabel').textContent = nfeInput.files[0]?.name || 'Arraste o XML aqui ou clique para escolher'; });
const dropzone = $('#dropzone');
for (const name of ['dragenter', 'dragover']) dropzone.addEventListener(name, (event) => {
  event.preventDefault(); dropzone.classList.add('dragging');
});
for (const name of ['dragleave', 'drop']) dropzone.addEventListener(name, (event) => {
  event.preventDefault(); dropzone.classList.remove('dragging');
});
dropzone.addEventListener('drop', (event) => {
  if (event.dataTransfer.files.length) { nfeInput.files = event.dataTransfer.files; $('#fileLabel').textContent = nfeInput.files[0].name; }
});

async function previewNfe(event) {
  event.preventDefault();
  const file = nfeInput.files[0];
  if (!file || !file.name.toLowerCase().endsWith('.xml')) return toast('Selecione um arquivo .xml.', true);
  const form = new FormData(); form.append('arquivo', file);
  const action = $('#importButton'); action.disabled = true; action.textContent = 'Lendo a nota...';
  try {
    const preview = await api('/nfe/preview', { method: 'POST', body: form });
    state.nfeFile = file; state.nfePreview = preview;
    renderNfePreview(preview); toast(`${preview.itens.length} itens reconhecidos. Revise antes da entrada.`);
  } catch (error) { toast(error.message, true); }
  finally { action.disabled = false; action.textContent = 'Ler itens da nota →'; }
}

async function confirmImport() {
  if (!state.nfePreview || !state.nfeFile) return;
  let choices;
  try { choices = importOptions(); } catch (error) { return toast(error.message, true); }
  const form = new FormData(); form.append('arquivo', state.nfeFile);
  form.append('opcoes', JSON.stringify(choices));
  const action = $('#confirmImport'); action.disabled = true; action.textContent = 'Registrando entrada...';
  try {
    const result = await api('/nfe/importar', { method: 'POST', body: form });
    await animateIntoProducts(result.produtoIds);
    state.nfePreview = null; state.nfeFile = null; $('#nfeForm').reset();
    $('#fileLabel').textContent = 'Arraste o XML aqui ou clique para escolher';
    toast(`NF-e ${result.numero}: ${result.unidades} unidades entraram em produtos.`);
  } catch (error) { toast(error.message, true); }
  finally { action.disabled = false; action.textContent = 'Confirmar entrada →'; }
}

function printReceipt() {
  if (!state.receipt) return;
  printWindow(`Comprovante #${state.receipt.id}`, (doc) => {
    const copy = $('#receiptContent').cloneNode(true);
    copy.className = 'receipt-print';
    doc.body.append(copy);
  });
}

document.addEventListener('click', (event) => {
  const viewButton = event.target.closest('[data-view]');
  if (viewButton) showView(viewButton.dataset.view);
  const action = event.target.closest('[data-action]');
  if (action?.dataset.action === 'new') openProduct();
});
$('#menuButton').addEventListener('click', () => $('#sidebar').classList.toggle('open'));
$('#logoutButton').addEventListener('click', async () => {
  try { await api('/auth/logout', { method: 'POST' }); }
  finally { location.replace('/login.html'); }
});
$('#groupSelect').addEventListener('change', switchGroup);
$('#groupForm').addEventListener('submit', createGroup);
$('#userForm').addEventListener('submit', createUser);
$('#closeModal').addEventListener('click', () => $('#productDialog').close());
$('#cancelModal').addEventListener('click', () => $('#productDialog').close());
$('#productForm').addEventListener('submit', saveProduct);
$('#cancelDelete').addEventListener('click', () => $('#deleteDialog').close());
$('#confirmDelete').addEventListener('click', confirmDelete);
$('#closeLabel').addEventListener('click', () => $('#labelDialog').close());
$('#cancelLabel').addEventListener('click', () => $('#labelDialog').close());
$('#printLabels').addEventListener('click', printLabels);
$('#closeReceipt').addEventListener('click', () => $('#receiptDialog').close());
$('#newSale').addEventListener('click', () => $('#receiptDialog').close());
$('#printReceipt').addEventListener('click', printReceipt);
$('#queryForm').addEventListener('submit', runQuery);
$('#searchInput').addEventListener('input', renderProducts);
$('#pdvSearch').addEventListener('input', renderPdvSearch);
$('#saleDiscount').addEventListener('input', updateTotals);
$('#salePayment').addEventListener('change', updateTotals);
$('#saleReceived').addEventListener('input', updateTotals);
$('#finishSale').addEventListener('click', finishSale);
$('#nfeForm').addEventListener('submit', previewNfe);
$('#confirmImport').addEventListener('click', confirmImport);

bootstrap().catch((error) => {
  if (error.message !== 'Faça login para continuar.') { document.body.style.visibility = ''; toast(error.message, true); }
});
