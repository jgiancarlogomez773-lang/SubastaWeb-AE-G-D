import test from 'node:test'
import assert from 'node:assert/strict'
import { validarRegistro, erroresDeServidor } from '../src/services/validacion.js'

const valido = { fullName: 'Ana Pérez', email: 'ana@example.test', password: 'Clave1234', confirmacion: 'Clave1234' }

test('datos válidos no producen errores', () => {
  assert.deepEqual(validarRegistro(valido), {})
})
test('campos vacíos son obligatorios', () => {
  const e = validarRegistro({ fullName: ' ', email: '', password: '', confirmacion: '' })
  assert.ok(e.fullName && e.email && e.password)
})
test('correo con formato inválido', () => {
  assert.ok(validarRegistro({ ...valido, email: 'ana@' }).email)
})
test('contraseña corta o larga', () => {
  assert.ok(validarRegistro({ ...valido, password: '1234567', confirmacion: '1234567' }).password)
  const larga = 'a'.repeat(101)
  assert.ok(validarRegistro({ ...valido, password: larga, confirmacion: larga }).password)
})
test('confirmación distinta', () => {
  assert.ok(validarRegistro({ ...valido, confirmacion: 'otra' }).confirmacion)
})
test('nombre de más de 150 caracteres', () => {
  assert.ok(validarRegistro({ ...valido, fullName: 'a'.repeat(151) }).fullName)
})
test('erroresDeServidor mapea details del 422', () => {
  const e = erroresDeServidor([{ field: 'email', message: 'mal' }, { field: 'email', message: 'otro' }, { field: 'password', message: 'corta' }])
  assert.deepEqual(e, { email: 'mal', password: 'corta' })
  assert.deepEqual(erroresDeServidor(undefined), {})
})

test('límites reales de registro y BCrypt UTF-8', () => {
  for (const password of ['a'.repeat(72), 'é'.repeat(36), 'Comprador2026!']) {
    assert.deepEqual(validarRegistro({ ...valido, password, confirmacion: password }), {})
  }
  for (const password of ['a'.repeat(73), 'é'.repeat(37), ' '.repeat(8)]) {
    assert.ok(validarRegistro({ ...valido, password, confirmacion: password }).password)
  }
  assert.ok(validarRegistro({ ...valido, fullName: 'a' }).fullName)
  assert.ok(validarRegistro({ ...valido, fullName: 'a'.repeat(101) }).fullName)
})
