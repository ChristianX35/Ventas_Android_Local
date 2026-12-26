import assert from 'node:assert/strict'
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing'
import { doc, setDoc, getDoc, serverTimestamp, writeBatch, setLogLevel } from 'firebase/firestore'
import { readFileSync } from 'node:fs'

setLogLevel('error')
const env = await initializeTestEnvironment({
  projectId: 'demo-ventas-gyg',
  firestore: { host: '127.0.0.1', port: 18443, rules: readFileSync('firestore.rules', 'utf8') }
})
try {
  await env.clearFirestore()
  await env.withSecurityRulesDisabled(ctx => setDoc(doc(ctx.firestore(), 'authorizedUsers/u'), {enabled:true}))
  const db = env.authenticatedContext('u').firestore()
  const ref = path => doc(db,path)
  const stamp = serverTimestamp()
  const product = {name:'Leche', barcode:'123', price:500, stock:20, minStock:1, active:true, updatedAt:stamp}
  const claim = (id, code='123') => {
    const batch = writeBatch(db)
    batch.set(ref('products/'+id), {...product,barcode:code})
    batch.set(ref('barcodeOwners/b'+encodeURIComponent(code)), {productId:id,code})
    return batch.commit()
  }
  const results = await Promise.allSettled([claim('x','789'), claim('y','789')])
  assert.equal(results.filter(r => r.status === 'fulfilled').length, 1)
  await assertSucceeds(claim('a'))
  await assertFails(claim('b'))
  await assertFails(setDoc(ref('products/b'), product))
  await assertSucceeds(claim('c','a/%'))
  const pack = writeBatch(db)
  pack.update(ref('products/a'),{presentations:[{name:'Pack', barcode:'456', price:900, units:2}],presentationBarcodes:['456'],updatedAt:stamp})
  pack.set(ref('barcodeOwners/b456'),{code:'456',productId:'a'})
  await assertSucceeds(pack.commit())
  await assertFails(claim('d','456'))
  console.log('OK reservas de unidad y pack')
  const dayKey='2026-01-01', day=ref('cashDays/'+dayKey)
  const close = movementAt => setDoc(ref(day.path+'/closes/'+Math.random()),{userId:'u',report:'Prueba',createdAt:stamp,movementAt})
  const staleCloseWithExpense = movementAt => {
    const batch = writeBatch(db)
    batch.set(day,{changedAt:stamp})
    batch.set(ref('expenses/simultaneo'),{dayKey,description:'Prueba',amount:300,category:'Otros',source:'Manual',createdAt:stamp,userId:'u',fromTill:true})
    batch.set(ref(day.path+'/closes/simultaneo'),{userId:'u',report:'Prueba',createdAt:stamp,movementAt})
    return batch.commit()
  }
  await assertSucceeds(close(null))
  await assertFails(staleCloseWithExpense(null))
  assert.equal((await getDoc(day)).exists(),false)
  const sale={dayKey,createdAt:stamp,userId:'u',payment:'Efectivo',total:500,lines:[{productId:'a',name:'Leche',barcode:'123',unitPrice:500,quantity:1,unitsPerSale:1,cost:null}]}
  await assertFails(setDoc(ref('sales/s'),sale))
  const batch=writeBatch(db)
  batch.set(day,{changedAt:stamp})
  batch.update(ref('products/a'),{stock:19,updatedAt:stamp})
  batch.set(ref('sales/s'),sale)
  await assertSucceeds(batch.commit())
  await assertFails(close(null))
  const version=(await getDoc(day)).data().changedAt
  await assertSucceeds(close(version))
  await assertFails(staleCloseWithExpense(version))
  assert.equal((await getDoc(ref('expenses/simultaneo'))).exists(),false)
  const expense=writeBatch(db)
  expense.set(day,{changedAt:stamp})
  expense.set(ref('expenses/e'),{dayKey,description:'Pan',amount:200,category:'Otros',source:'Manual',createdAt:stamp,userId:'u',fromTill:true})
  await assertSucceeds(expense.commit())
  await assertFails(close(version))
  console.log('OK cierre vacío, venta, gasto y rechazo de cierre obsoleto')
  await assertSucceeds(setDoc(ref('suppliers/pan'), {name:'Panadería de prueba',phone:'',updatedAt:stamp}))
  const invoice = {dayKey,description:'Panadería de prueba',amount:14280,category:'Compras',source:'Factura (OCR)',
    createdAt:stamp,userId:'u',fromTill:true,supplier:'pan',folio:'883',received:{a:6}}
  const receive = (id, data, stock) => {
    const batch=writeBatch(db)
    batch.set(day,{changedAt:stamp})
    batch.update(ref('products/a'),{stock,updatedAt:stamp})
    batch.set(ref('expenses/'+id),data)
    return batch.commit()
  }
  await assertFails(receive('id-incorrecto',invoice,25))
  await assertFails(receive('pan_883',{...invoice,folio:''},25))
  await assertFails(receive('ausente_883',{...invoice,supplier:'ausente'},25))
  await assertFails(receive('pan_883',{...invoice,amount:0},25))
  assert.equal((await getDoc(ref('products/a'))).data().stock,19)
  await assertSucceeds(receive('pan_883',invoice,25))
  const invoiceVersion=(await getDoc(day)).data().changedAt
  await assertFails(receive('pan_883',invoice,31))
  await assertSucceeds(close(invoiceVersion))
  assert.equal((await getDoc(ref('products/a'))).data().stock,25)
  assert.equal((await getDoc(ref('expenses/pan_883'))).data().amount,14280)
  console.log('OK factura con recepción atómica y rechazo de duplicados sin volver a subir stock')
  const large=writeBatch(db), revision='12345678901234567890'
  const lines=Array(56).fill(sale.lines[0])
  large.set(day,{changedAt:stamp})
  for(let i=0;i<8;i++) large.set(ref('sales/m/checks/'+revision+i),{lines:lines.slice(0,7),total:3500})
  large.set(ref('sales/m'),{...sale,revision,lines,total:28000})
  await assertSucceeds(large.commit())
  console.log('OK venta de 56 líneas')
  const edit=writeBatch(db)
  edit.set(day,{changedAt:stamp})
  edit.update(ref('sales/s'),{updatedAt:stamp,total:1000,lines:[{...sale.lines[0],quantity:2}]})
  await assertSucceeds(edit.commit())
  const beforeCancel=(await getDoc(ref('sales/s'))).data()
  const cancel=writeBatch(db)
  cancel.set(day,{changedAt:stamp})
  cancel.set(ref('cancelledSales/s'),{sale:beforeCancel,by:'u',at:stamp})
  cancel.delete(ref('sales/s'))
  await assertSucceeds(cancel.commit())
  console.log('OK corrección y anulación')
} finally {
  await env.cleanup()
}
