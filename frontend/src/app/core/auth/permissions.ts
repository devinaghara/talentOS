import { CurrentUserResponse } from '../../api/models';

/** The permission names the API puts in /auth/me (generated from the OpenAPI enum, so it can't drift). */
export type Permission = NonNullable<CurrentUserResponse['permissions']>[number];
