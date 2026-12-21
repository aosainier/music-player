import test from 'node:test'
import assert from 'node:assert/strict'
import {
    ROLES,
    findRoleRouteByPath,
    getAllowedRoleRoutes,
    getRoleMenuItems,
    hasRequiredRole,
    normalizeRole
} from '../src/utils/roleAccess.js'

test('normalizeRole defaults unknown or missing values to USER', () => {
    assert.equal(normalizeRole('ADMIN'), ROLES.ADMIN)
    assert.equal(normalizeRole('creator'), ROLES.CREATOR)
    assert.equal(normalizeRole(' user '), ROLES.USER)
    assert.equal(normalizeRole(null), ROLES.USER)
    assert.equal(normalizeRole(undefined), ROLES.USER)
    assert.equal(normalizeRole('SUPER_UNKNOWN'), ROLES.USER)
})

test('hasRequiredRole checks role membership properly', () => {
    assert.equal(hasRequiredRole('USER', []), true)
    assert.equal(hasRequiredRole('USER', ['USER']), true)
    assert.equal(hasRequiredRole('USER', ['CREATOR', 'ADMIN']), false)
    assert.equal(hasRequiredRole('CREATOR', ['CREATOR', 'ADMIN']), true)
    assert.equal(hasRequiredRole('CREATOR', ['ADMIN']), false)
    assert.equal(hasRequiredRole('ADMIN', ['ADMIN']), true)
    assert.equal(hasRequiredRole('ADMIN', ['USER']), false)
})

test('getRoleMenuItems returns expected navigation entries per role', () => {
    assert.deepEqual(
        getRoleMenuItems('USER').map((item) => item.label),
        ['成为创作者']
    )
    assert.deepEqual(
        getRoleMenuItems('CREATOR').map((item) => item.label),
        ['创作者工作台']
    )
    assert.deepEqual(
        getRoleMenuItems('ADMIN').map((item) => item.label),
        ['创作者工作台', '管理后台']
    )
    assert.deepEqual(
        getRoleMenuItems(undefined).map((item) => item.path),
        ['/main/creator-apply']
    )
})

test('getAllowedRoleRoutes filters dynamic routes by role', () => {
    assert.deepEqual(
        getAllowedRoleRoutes('USER').map((def) => def.name),
        ['CreatorApply']
    )
    assert.deepEqual(
        getAllowedRoleRoutes('CREATOR').map((def) => def.name),
        ['CreatorStudio']
    )
    assert.deepEqual(
        getAllowedRoleRoutes('ADMIN').map((def) => def.name),
        ['CreatorStudio', 'AdminDashboard']
    )
})

test('findRoleRouteByPath matches normalized paths and ignores unrelated paths', () => {
    assert.equal(findRoleRouteByPath('/main/creator-apply')?.name, 'CreatorApply')
    assert.equal(findRoleRouteByPath('/main/creator-studio/?tab=stats')?.name, 'CreatorStudio')
    assert.equal(findRoleRouteByPath('/main/admin#reports')?.name, 'AdminDashboard')
    assert.equal(findRoleRouteByPath('/main/home'), null)
    assert.equal(findRoleRouteByPath(null), null)
})
